package ch.wolffson.tandoor2bring

import android.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Kodiert die Zugangsdaten als kompakten Text-Code ("t2b1:…"), der z. B. per
 * Messenger verschickt und auf einem anderen Gerät importiert werden kann.
 * Achtung: Der Code enthält Token und Passwort im Klartext (Base64 ist keine
 * Verschlüsselung) – nur an vertrauenswürdige Personen weitergeben.
 */
object SettingsCodec {

    private const val PREFIX = "t2b1:"

    fun encode(s: AppSettings): String {
        val o = buildJsonObject {
            put("tandoorUrl", s.tandoorUrl)
            put("tandoorToken", s.tandoorToken)
            put("bringEmail", s.bringEmail)
            put("bringPassword", s.bringPassword)
            put("bringListUuid", s.bringListUuid)
            put("bringListName", s.bringListName)
        }
        return PREFIX + Base64.encodeToString(
            o.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP
        )
    }

    /** Findet den Code auch in umgebendem Text (z. B. einer Messenger-Nachricht). */
    fun decode(text: String): AppSettings? {
        val idx = text.indexOf(PREFIX)
        if (idx < 0) return null
        val payload = text.substring(idx + PREFIX.length).takeWhile { !it.isWhitespace() }
        return try {
            val o = Json.parseToJsonElement(
                String(Base64.decode(payload, Base64.DEFAULT), Charsets.UTF_8)
            ).jsonObject
            fun f(key: String) = o[key]?.jsonPrimitive?.contentOrNull ?: ""
            val s = AppSettings(
                tandoorUrl = f("tandoorUrl"),
                tandoorToken = f("tandoorToken"),
                bringEmail = f("bringEmail"),
                bringPassword = f("bringPassword"),
                bringListUuid = f("bringListUuid"),
                bringListName = f("bringListName")
            )
            if (s.tandoorUrl.isBlank() && s.bringEmail.isBlank()) null else s
        } catch (e: Exception) {
            null
        }
    }
}
