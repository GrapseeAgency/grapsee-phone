import com.grapsee.phone.DialRules
import java.io.File
fun main(args: Array<String>) {
    val rows = File(args.single()).readLines().filter { it.isNotBlank() }
    for (row in rows) {
        val (id, encoded, expected) = row.split('\t')
        val raw = if (encoded == "-") "" else encoded.chunked(2).map { it.toInt(16).toByte() }.toByteArray().decodeToString()
        val actual = DialRules.normalize(raw) ?: "!"
        check(actual == expected) { "Mismatch: "+id }
    }
    println("Android dial vectors: " + rows.size + " passed")
}
