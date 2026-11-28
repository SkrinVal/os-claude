package app.orbit.mobile

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors

/** Verbindung zum Programm "Orbit PC" im WLAN. */
object PcLink {
    const val PORT = 47110
    private const val DISCOVERY = 47111

    var host by mutableStateOf("")
    var code by mutableStateOf("")
    var name by mutableStateOf("")
    var status by mutableStateOf("Nicht eingerichtet")
    var connected by mutableStateOf(false)

    private val exec = Executors.newSingleThreadExecutor()
    private var sock: Socket? = null
    private var out: BufferedWriter? = null
    private var inp: BufferedReader? = null
    private var loaded = false

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = ctx.getSharedPreferences("pc", Context.MODE_PRIVATE)
        host = p.getString("host", "") ?: ""
        code = p.getString("code", "") ?: ""
        name = p.getString("name", "") ?: ""
        status = if (host.isEmpty()) "Nicht eingerichtet" else "Bereit"
    }

    fun save(ctx: Context, h: String, c: String, n: String = name) {
        host = h.trim()
        code = c.trim()
        name = n
        ctx.getSharedPreferences("pc", Context.MODE_PRIVATE).edit()
            .putString("host", host).putString("code", code).putString("name", name).apply()
        exec.execute { close() }
    }

    private fun close() {
        runCatching { sock?.close() }
        sock = null
        out = null
        inp = null
        connected = false
    }

    private fun ensure() {
        val s0 = sock
        if (s0 != null && s0.isConnected && !s0.isClosed) return
        if (host.isEmpty() || code.isEmpty()) throw IllegalStateException("PC nicht eingerichtet")
        val s = Socket()
        s.connect(InetSocketAddress(host, PORT), 2500)
        s.tcpNoDelay = true
        s.soTimeout = 5000
        val w = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
        val r = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
        w.write("AUTH $code\n")
        w.flush()
        val ok = r.readLine()
        if (ok != "OK") {
            runCatching { s.close() }
            throw IllegalStateException("Code falsch")
        }
        sock = s
        out = w
        inp = r
        connected = true
    }

    private fun needsReply(line: String) = !(line.startsWith("MOVE") || line.startsWith("SCROLL") || line.startsWith("DOWN") || line.startsWith("UP "))

    /** Schickt einen Befehl. onDone bekommt Antwort oder Fehlertext. */
    fun send(line: String, onDone: ((ok: Boolean, msg: String) -> Unit)? = null) {
        exec.execute {
            var res: Result<String> = Result.failure(IllegalStateException())
            for (attempt in 0..1) {
                res = runCatching {
                    ensure()
                    out!!.write(line + "\n")
                    out!!.flush()
                    if (needsReply(line)) inp!!.readLine() ?: throw IllegalStateException("Verbindung weg") else "OK"
                }
                if (res.isSuccess) break
                close()
                if (res.exceptionOrNull()?.message == "Code falsch") break
            }
            val ok = res.isSuccess && res.getOrNull()?.startsWith("ERR") != true
            val msg = res.getOrNull() ?: (res.exceptionOrNull()?.message ?: "PC nicht erreichbar")
            status = when {
                ok -> "Verbunden" + if (name.isNotEmpty()) " mit $name" else ""
                msg == "Code falsch" -> "Code falsch"
                else -> "PC nicht erreichbar"
            }
            onDone?.invoke(ok, if (ok) msg else status)
        }
    }

    /** Sucht Orbit PC im WLAN. Liefert Liste aus (IP, Name). */
    fun discover(onFound: (List<Pair<String, String>>) -> Unit) {
        Thread {
            val found = mutableListOf<Pair<String, String>>()
            runCatching {
                DatagramSocket().use { s ->
                    s.broadcast = true
                    s.soTimeout = 400
                    val msg = "ORBIT?".toByteArray()
                    repeat(3) { s.send(DatagramPacket(msg, msg.size, InetAddress.getByName("255.255.255.255"), DISCOVERY)) }
                    val buf = ByteArray(128)
                    val end = System.currentTimeMillis() + 1800
                    while (System.currentTimeMillis() < end) {
                        val p = DatagramPacket(buf, buf.size)
                        val got = runCatching { s.receive(p) }.isSuccess
                        if (!got) continue
                        val t = String(p.data, 0, p.length).split(" ")
                        val ip = p.address.hostAddress ?: continue
                        if (t.firstOrNull() == "ORBIT" && found.none { it.first == ip }) found += ip to (t.getOrNull(1) ?: "PC")
                    }
                }
            }
            onFound(found)
        }.start()
    }
}
