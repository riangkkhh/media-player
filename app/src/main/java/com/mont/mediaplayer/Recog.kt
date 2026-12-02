package com.mont.mediaplayer

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class FloatBuf(cap: Int = 1 shl 18) {
    var a = FloatArray(cap)
    var n = 0
    fun add(v: Float) {
        if (n == a.size) a = a.copyOf(a.size * 2)
        a[n++] = v
    }
}

class LongBuf(cap: Int = 1 shl 14) {
    var a = LongArray(cap)
    var n = 0
    fun add(v: Long) {
        if (n == a.size) a = a.copyOf(a.size * 2)
        a[n++] = v
    }
}

class Fft(private val n: Int) {
    private val cosT = FloatArray(n / 2) { cos(2.0 * PI * it / n).toFloat() }
    private val sinT = FloatArray(n / 2) { (-sin(2.0 * PI * it / n)).toFloat() }
    private val rev = IntArray(n).also { r ->
        val bits = Integer.numberOfTrailingZeros(n)
        for (i in 0 until n) r[i] = Integer.reverse(i) ushr (32 - bits)
    }

    fun transform(re: FloatArray, im: FloatArray) {
        for (i in 0 until n) {
            val j = rev[i]
            if (j > i) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var size = 2
        while (size <= n) {
            val half = size / 2
            val step = n / size
            var i = 0
            while (i < n) {
                var k = 0
                for (j in i until i + half) {
                    val wr = cosT[k]
                    val wi = sinT[k]
                    val xr = re[j + half] * wr - im[j + half] * wi
                    val xi = re[j + half] * wi + im[j + half] * wr
                    re[j + half] = re[j] - xr
                    im[j + half] = im[j] - xi
                    re[j] += xr
                    im[j] += xi
                    k += step
                }
                i += size
            }
            size *= 2
        }
    }
}

/** Decodes a song to mono float PCM at 11025 Hz using the platform codecs. */
object AudioDecoder {
    const val RATE = 11025

    fun decode(ctx: Context, uri: Uri, maxSeconds: Int): FloatArray? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(ctx, uri, null)
            var track = -1
            for (i in 0 until ex.trackCount) {
                val mm = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
                if (mm.startsWith("audio/")) { track = i; break }
            }
            if (track < 0) return null
            ex.selectTrack(track)
            val fmt = ex.getTrackFormat(track)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return null
            var rate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            var channels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            val c = MediaCodec.createDecoderByType(mime)
            codec = c
            c.configure(fmt, null, null, 0)
            c.start()

            var dec = max(1, rate / RATE)
            var effRate = rate / dec
            val out = FloatBuf()
            var acc = 0f
            var cnt = 0
            val info = MediaCodec.BufferInfo()
            var inDone = false
            var outDone = false
            var idle = 0
            while (!outDone && out.n < maxSeconds * effRate) {
                if (!inDone) {
                    val ii = c.dequeueInputBuffer(5000)
                    if (ii >= 0) {
                        val ib = c.getInputBuffer(ii)
                        val n = if (ib != null) ex.readSampleData(ib, 0) else -1
                        if (n < 0) {
                            c.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            c.queueInputBuffer(ii, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val oi = c.dequeueOutputBuffer(info, 5000)
                if (oi >= 0) {
                    idle = 0
                    val ob = c.getOutputBuffer(oi)
                    if (ob != null && info.size > 0) {
                        ob.position(info.offset)
                        ob.limit(info.offset + info.size)
                        val sb = ob.order(ByteOrder.nativeOrder()).asShortBuffer()
                        val n = sb.remaining()
                        var i = 0
                        while (i + channels <= n) {
                            var s = 0f
                            for (ch in 0 until channels) s += sb.get(i + ch)
                            acc += s / (channels * 32768f)
                            cnt++
                            if (cnt == dec) {
                                out.add(acc / dec)
                                acc = 0f
                                cnt = 0
                            }
                            i += channels
                        }
                    }
                    c.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                } else if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val nf = c.outputFormat
                    if (nf.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (nf.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        rate = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        dec = max(1, rate / RATE)
                        effRate = rate / dec
                        acc = 0f
                        cnt = 0
                    }
                } else if (oi == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (inDone) { idle++; if (idle > 200) break }
                }
            }
            if (out.n < 2 * effRate) return null
            return resample(out.a, out.n, effRate, RATE)
        } catch (e: Throwable) {
            return null
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { ex.release() } catch (_: Throwable) {}
        }
    }

    private fun resample(x: FloatArray, n: Int, from: Int, to: Int): FloatArray {
        if (from == to) return x.copyOf(n)
        val m = (n.toLong() * to / from).toInt()
        val y = FloatArray(m)
        val r = from.toDouble() / to
        for (k in 0 until m) {
            val p = k * r
            val i = p.toInt()
            val f = (p - i).toFloat()
            val a = x[min(i, n - 1)]
            val b = if (i + 1 < n) x[i + 1] else a
            y[k] = a + (b - a) * f
        }
        return y
    }
}

object Spectral {
    const val WIN = 1024
    const val HOP = 512
    const val BINS = 512
    private const val CH_WIN = 4096
    private const val CH_HOP = 2205

    private val fft1024 = Fft(WIN)
    private val hann1024 = FloatArray(WIN) { (0.5 - 0.5 * cos(2.0 * PI * it / (WIN - 1))).toFloat() }
    private val fft4096 = Fft(CH_WIN)
    private val hann4096 = FloatArray(CH_WIN) { (0.5 - 0.5 * cos(2.0 * PI * it / (CH_WIN - 1))).toFloat() }
    private val pcOfBin = IntArray(CH_WIN / 2 + 1) { b ->
        val f = b * AudioDecoder.RATE.toDouble() / CH_WIN
        if (f < 110.0 || f > 1100.0) -1 else {
            val midi = 69.0 + 12.0 * ln(f / 440.0) / ln(2.0)
            ((midi.roundToInt() % 12) + 12) % 12
        }
    }

    /** Log-magnitude spectrogram, frames * BINS. */
    fun spectrogram(x: FloatArray): Pair<FloatArray, Int> {
        val frames = (x.size - WIN) / HOP + 1
        if (frames <= 0) return Pair(FloatArray(0), 0)
        val spec = FloatArray(frames * BINS)
        val re = FloatArray(WIN)
        val im = FloatArray(WIN)
        for (t in 0 until frames) {
            val off = t * HOP
            for (i in 0 until WIN) { re[i] = x[off + i] * hann1024[i]; im[i] = 0f }
            fft1024.transform(re, im)
            val base = t * BINS
            for (b in 0 until BINS) {
                spec[base + b] = ln(1f + 20f * sqrt(re[b] * re[b] + im[b] * im[b]))
            }
        }
        return Pair(spec, frames)
    }

    private fun temporalMax(spec: FloatArray, frames: Int, t: Int, b: Int): Boolean {
        val v = spec[t * BINS + b]
        val t0 = max(0, t - 5)
        val t1 = min(frames - 1, t + 5)
        val b0 = max(0, b - 2)
        val b1 = min(BINS - 1, b + 2)
        for (tt in t0..t1) {
            val base = tt * BINS
            for (bb in b0..b1) {
                if ((tt != t || bb != b) && spec[base + bb] > v) return false
            }
        }
        return true
    }

    /** Constellation peaks packed as t * BINS + bin. */
    fun peaks(spec: FloatArray, frames: Int): IntArray {
        val out = LongBuf()
        val lo = 4
        val hi = 400
        for (t in 0 until frames) {
            val base = t * BINS
            var sum = 0f
            var sq = 0f
            for (b in lo until hi) { val v = spec[base + b]; sum += v; sq += v * v }
            val cntF = (hi - lo).toFloat()
            val mean = sum / cntF
            val std = sqrt(max(0f, sq / cntF - mean * mean))
            val thr = mean + 1.6f * std
            var b1 = -1; var v1 = 0f
            var b2 = -1; var v2 = 0f
            var b3 = -1; var v3 = 0f
            for (b in lo + 3 until hi - 3) {
                val v = spec[base + b]
                if (v <= thr) continue
                var ok = true
                for (d in 1..3) {
                    if (spec[base + b - d] > v || spec[base + b + d] >= v) { ok = false; break }
                }
                if (!ok) continue
                if (v > v1) { b3 = b2; v3 = v2; b2 = b1; v2 = v1; b1 = b; v1 = v }
                else if (v > v2) { b3 = b2; v3 = v2; b2 = b; v2 = v }
                else if (v > v3) { b3 = b; v3 = v }
            }
            if (b1 >= 0 && temporalMax(spec, frames, t, b1)) out.add((t * BINS + b1).toLong())
            if (b2 >= 0 && temporalMax(spec, frames, t, b2)) out.add((t * BINS + b2).toLong())
            if (b3 >= 0 && temporalMax(spec, frames, t, b3)) out.add((t * BINS + b3).toLong())
        }
        return IntArray(out.n) { out.a[it].toInt() }
    }

    /** Peak pairs -> packed (hash shl 32) or anchorFrame. */
    fun hashes(peaks: IntArray, fan: Int): LongArray {
        val out = LongBuf()
        for (i in peaks.indices) {
            val t1 = peaks[i] / BINS
            val f1 = (peaks[i] % BINS) shr 1
            var cnt = 0
            var j = i + 1
            while (j < peaks.size && cnt < fan) {
                val t2 = peaks[j] / BINS
                val dt = t2 - t1
                if (dt > 63) break
                if (dt >= 1) {
                    val f2 = (peaks[j] % BINS) shr 1
                    val h = (f1 shl 14) or (f2 shl 6) or dt
                    out.add((h.toLong() shl 32) or t1.toLong())
                    cnt++
                }
                j++
            }
        }
        return out.a.copyOf(out.n)
    }

    /** 12-bin pitch-class profile per 200 ms, frames * 12 bytes. */
    fun chroma(x: FloatArray): ByteArray {
        val frames = (x.size - CH_WIN) / CH_HOP + 1
        if (frames <= 0) return ByteArray(0)
        val out = ByteArray(frames * 12)
        val re = FloatArray(CH_WIN)
        val im = FloatArray(CH_WIN)
        val acc = FloatArray(12)
        for (t in 0 until frames) {
            val off = t * CH_HOP
            for (i in 0 until CH_WIN) { re[i] = x[off + i] * hann4096[i]; im[i] = 0f }
            fft4096.transform(re, im)
            java.util.Arrays.fill(acc, 0f)
            for (b in 1..CH_WIN / 2) {
                val pc = pcOfBin[b]
                if (pc >= 0) acc[pc] += sqrt(sqrt(re[b] * re[b] + im[b] * im[b]))
            }
            var mx = 0f
            for (k in 0 until 12) if (acc[k] > mx) mx = acc[k]
            if (mx > 0f) {
                for (k in 0 until 12) out[t * 12 + k] = (acc[k] / mx * 255f).toInt().coerceIn(0, 255).toByte()
            }
        }
        return out
    }

    /** Pitch classes (0..11) of the voiced frames of a hummed recording (YIN-style). */
    fun humPitchClasses(x: FloatArray): IntArray {
        val w = 1024
        val minLag = 14
        val maxLag = 140
        val out = ArrayList<Int>()
        val d = FloatArray(maxLag + 1)
        val cm = FloatArray(maxLag + 1)
        var pos = 0
        while (pos + w + maxLag < x.size) {
            var e = 0f
            for (i in 0 until w) e += x[pos + i] * x[pos + i]
            if (sqrt(e / w) > 0.008f) {
                for (tau in 1..maxLag) {
                    var s = 0f
                    for (i in 0 until w) { val df = x[pos + i] - x[pos + i + tau]; s += df * df }
                    d[tau] = s
                }
                cm[0] = 1f
                var run = 0f
                for (tau in 1..maxLag) {
                    run += d[tau]
                    cm[tau] = if (run > 0f) d[tau] * tau / run else 1f
                }
                var best = -1
                var tau = minLag
                while (tau < maxLag) {
                    if (cm[tau] < 0.2f) {
                        while (tau + 1 < maxLag && cm[tau + 1] < cm[tau]) tau++
                        best = tau
                        break
                    }
                    tau++
                }
                if (best > 0) {
                    val f = AudioDecoder.RATE.toDouble() / best
                    val midi = 69.0 + 12.0 * ln(f / 440.0) / ln(2.0)
                    out.add(((midi.roundToInt() % 12) + 12) % 12)
                }
            }
            pos += CH_HOP
        }
        return out.toIntArray()
    }
}

data class Hit(val item: Item, val label: String, val strong: Boolean)
data class RecogOut(val hits: List<Hit>, val message: String)

/** Local song identification: builds an on-device index of the library and matches recordings against it. */
object Recog {
    var total by mutableIntStateOf(0)
    var done by mutableIntStateOf(0)
    var running by mutableStateOf(false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    private var loadedCount = -1
    private var fpSorted = LongArray(0)
    private var keys: List<String> = emptyList()
    private var chroma: List<FloatArray> = emptyList()

    private fun dir(ctx: Context): File = File(ctx.applicationContext.filesDir, "recog").also { it.mkdirs() }

    fun startIndexing(ctx: Context) {
        if (running) return
        val app = ctx.applicationContext
        val d = dir(app)
        val songs = Library.items.filter { !it.isVideo }
        total = songs.size
        done = songs.count { File(d, "${it.key}.fp").exists() }
        val todo = songs.filter { !File(d, "${it.key}.fp").exists() && !File(d, "${it.key}.fail").exists() }
        if (todo.isEmpty()) return
        running = true
        job = scope.launch {
            try {
                for (chunk in todo.chunked(2)) {
                    ensureActive()
                    coroutineScope { chunk.map { s -> async { indexOne(app, d, s) } }.awaitAll() }
                    done = songs.count { File(d, "${it.key}.fp").exists() }
                }
            } finally {
                withContext(NonCancellable) { running = false }
            }
        }
    }

    fun stopIndexing() {
        job?.cancel()
    }

    private fun indexOne(ctx: Context, d: File, s: Item) {
        try {
            val x = AudioDecoder.decode(ctx, s.uri, 240)
            if (x == null) {
                File(d, "${s.key}.fail").writeText("x")
                return
            }
            val sp = Spectral.spectrogram(x)
            val peaks = Spectral.peaks(sp.first, sp.second)
            val hs = Spectral.hashes(peaks, 3)
            val bb = ByteBuffer.allocate(hs.size * 8)
            for (v in hs) {
                bb.putInt((v ushr 32).toInt())
                bb.putInt((v and 0xFFFFFFFFL).toInt())
            }
            File(d, "${s.key}.ch").writeBytes(Spectral.chroma(x))
            File(d, "${s.key}.fp").writeBytes(bb.array())
        } catch (e: Throwable) {
            try { File(d, "${s.key}.fail").writeText("x") } catch (_: Throwable) {}
        }
    }

    private fun load(ctx: Context) {
        val d = dir(ctx)
        val songs = Library.items.filter { !it.isVideo && File(d, "${it.key}.fp").exists() }
        if (songs.size == loadedCount) return
        val ks = ArrayList<String>()
        val chs = ArrayList<FloatArray>()
        val all = LongBuf(1 shl 20)
        songs.forEachIndexed { id, s ->
            if (id > 0xFFFF) return@forEachIndexed
            try {
                val bytes = File(d, "${s.key}.fp").readBytes()
                val ib = ByteBuffer.wrap(bytes).asIntBuffer()
                val n = ib.remaining() / 2
                for (i in 0 until n) {
                    val h = ib.get(2 * i)
                    val t = ib.get(2 * i + 1)
                    all.add((h.toLong() shl 32) or (id.toLong() shl 16) or (t.toLong() and 0xFFFF))
                }
                val cf = File(d, "${s.key}.ch")
                val cb = if (cf.exists()) cf.readBytes() else ByteArray(0)
                chs.add(FloatArray(cb.size) { (cb[it].toInt() and 0xFF) / 255f })
                ks.add(s.key)
            } catch (_: Throwable) {
                chs.add(FloatArray(0))
                ks.add(s.key)
            }
        }
        val arr = all.a.copyOf(all.n)
        java.util.Arrays.sort(arr)
        fpSorted = arr
        keys = ks
        chroma = chs
        loadedCount = songs.size
    }

    private fun lowerBound(a: LongArray, key: Long): Int {
        var lo = 0
        var hi = a.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (a[mid] < key) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** Matches a recording of the song itself (played from a speaker). */
    suspend fun matchListen(ctx: Context, x: FloatArray): RecogOut = withContext(Dispatchers.Default) {
        load(ctx)
        if (keys.isEmpty()) return@withContext RecogOut(emptyList(), "הספרייה עדיין לא הוכנה לזיהוי")
        val sp = Spectral.spectrogram(x)
        val hs = Spectral.hashes(Spectral.peaks(sp.first, sp.second), 5)
        val votes = HashMap<Long, Int>()
        for (q in hs) {
            val h = q ushr 32
            val tq = (q and 0xFFFFFFFFL).toInt()
            var p = lowerBound(fpSorted, h shl 32)
            while (p < fpSorted.size && (fpSorted[p] ushr 32) == h) {
                val v = fpSorted[p]
                val id = ((v ushr 16) and 0xFFFF).toInt()
                val ts = (v and 0xFFFF).toInt()
                val k = (id.toLong() shl 32) or (ts - tq + 0x10000).toLong()
                votes[k] = (votes[k] ?: 0) + 1
                p++
            }
        }
        val best = HashMap<Int, Int>()
        for ((k, c) in votes) {
            val id = (k ushr 32).toInt()
            val c2 = c + (votes[k - 1] ?: 0) + (votes[k + 1] ?: 0)
            if (c2 > (best[id] ?: 0)) best[id] = c2
        }
        val top = best.entries.sortedByDescending { it.value }.take(5)
        if (top.isEmpty() || top[0].value < 6) {
            return@withContext RecogOut(emptyList(), "לא נמצאה התאמה. קרבו את הטלפון לרמקול ונסו שוב")
        }
        val first = top[0].value
        val second = if (top.size > 1) top[1].value else 0
        val strong = first >= 12 && first >= second * 1.6
        val hits = top.mapIndexedNotNull { i, e ->
            val item = Library.byKey[keys[e.key]] ?: return@mapIndexedNotNull null
            Hit(item, if (i == 0 && strong) "התאמה גבוהה" else "אפשרות", i == 0 && strong)
        }
        RecogOut(hits, if (strong) "" else "התוצאות אינן וודאיות")
    }

    private fun cost(s: FloatArray, j: Int, c: Int): Float {
        val b = j * 12
        val sim = s[b + c] + 0.35f * (s[b + (c + 11) % 12] + s[b + (c + 1) % 12])
        return 1f - (if (sim > 1f) 1f else sim)
    }

    private fun dtwScore(s: FloatArray, hp: IntArray): Float {
        val nF = s.size / 12
        val n = hp.size
        if (nF < n) return 1f
        var prev = FloatArray(nF)
        var cur = FloatArray(nF)
        var best = Float.MAX_VALUE
        for (k in 0 until 12) {
            val c00 = (hp[0] + k) % 12
            for (j in 0 until nF) prev[j] = cost(s, j, c00)
            for (i in 1 until n) {
                val c0 = (hp[i] + k) % 12
                cur[0] = prev[0] + cost(s, 0, c0)
                for (j in 1 until nF) {
                    var m = prev[j - 1]
                    if (prev[j] < m) m = prev[j]
                    if (cur[j - 1] < m) m = cur[j - 1]
                    cur[j] = m + cost(s, j, c0)
                }
                val t = prev
                prev = cur
                cur = t
            }
            for (j in 0 until nF) if (prev[j] < best) best = prev[j]
        }
        return best / n
    }

    /** Experimental: matches a hummed melody against the pitch-class profile of every song. */
    suspend fun matchHum(ctx: Context, x: FloatArray): RecogOut = withContext(Dispatchers.Default) {
        load(ctx)
        if (keys.isEmpty()) return@withContext RecogOut(emptyList(), "הספרייה עדיין לא הוכנה לזיהוי")
        val hp = Spectral.humPitchClasses(x)
        if (hp.size < 12) {
            return@withContext RecogOut(emptyList(), "לא נקלט מספיק זמזום. זמזמו בקול ברור לפחות 5 שניות")
        }
        val idx = chroma.indices.filter { chroma[it].size >= hp.size * 12 }
        val parts = idx.chunked((idx.size + 3) / 4 + 1)
        val scored = coroutineScope {
            parts.map { part -> async { part.map { it to dtwScore(chroma[it], hp) } } }.awaitAll().flatten()
        }.sortedBy { it.second }
        if (scored.size < 2) return@withContext RecogOut(emptyList(), "אין מספיק שירים מאונדקסים")
        var mean = 0f
        for (p in scored) mean += p.second
        mean /= scored.size
        var v = 0f
        for (p in scored) v += (p.second - mean) * (p.second - mean)
        val std = sqrt(v / scored.size).coerceAtLeast(1e-4f)
        val z = (mean - scored[0].second) / std
        val level = if (z >= 3.5f) 2 else if (z >= 2.6f) 1 else 0
        val hits = scored.take(5).mapIndexedNotNull { i, p ->
            val item = Library.byKey[keys[p.first]] ?: return@mapIndexedNotNull null
            val label = when {
                i == 0 && level == 2 -> "התאמה גבוהה"
                i == 0 && level == 1 -> "התאמה בינונית"
                i == 0 -> "ניחוש"
                else -> "אפשרות"
            }
            Hit(item, label, i == 0 && level == 2)
        }
        RecogOut(hits, if (level == 0) "זיהוי בזמזום הוא ניסיוני — אלה הניחושים הקרובים ביותר" else "")
    }

    /** Records from the microphone (44.1 kHz down to 11.025 kHz mono). */
    suspend fun record(maxSec: Int, onLevel: (Float) -> Unit, shouldStop: () -> Boolean): FloatArray? =
        withContext(Dispatchers.IO) {
            val srcRate = 44100
            val minBuf = AudioRecord.getMinBufferSize(srcRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuf <= 0) return@withContext null
            val rec = try {
                AudioRecord(MediaRecorder.AudioSource.MIC, srcRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 4)
            } catch (e: Throwable) {
                return@withContext null
            }
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                return@withContext null
            }
            val out = FloatBuf()
            val buf = ShortArray(4096)
            try {
                rec.startRecording()
                val start = System.currentTimeMillis()
                var acc = 0f
                var cnt = 0
                while (isActive && !shouldStop() && System.currentTimeMillis() - start < maxSec * 1000L) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n < 0) break
                    if (n == 0) continue
                    var e = 0f
                    for (i in 0 until n) {
                        val v = buf[i] / 32768f
                        e += v * v
                        acc += v
                        cnt++
                        if (cnt == 4) {
                            out.add(acc / 4f)
                            acc = 0f
                            cnt = 0
                        }
                    }
                    onLevel(sqrt(e / n))
                }
            } finally {
                try { rec.stop() } catch (_: Throwable) {}
                rec.release()
            }
            out.a.copyOf(out.n)
        }
}
