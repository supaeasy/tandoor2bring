package ch.wolffson.tandoor2bring.optimize

import ch.wolffson.tandoor2bring.shop.Http
import ch.wolffson.tandoor2bring.shop.Shop
import ch.wolffson.tandoor2bring.shop.ShopException
import ch.wolffson.tandoor2bring.shop.arr
import ch.wolffson.tandoor2bring.shop.str
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class Place(val address: String, val lat: Double, val lon: Double) {

    /** Kompakte Speicherform für die Einstellungen: "Adresse|lat|lon". */
    fun encode() = "$address|$lat|$lon"

    companion object {
        fun decode(s: String?): Place? {
            val parts = s?.split('|') ?: return null
            if (parts.size != 3) return null
            return Place(parts[0], parts[1].toDoubleOrNull() ?: return null, parts[2].toDoubleOrNull() ?: return null)
        }

        // Startwerte rund um Uster (per Nominatim ermittelt), in den Einstellungen änderbar
        val DEFAULT_HOME = Place("Uster", 47.35120, 8.71792)
        val DEFAULT_SHOPS = mapOf(
            Shop.ALIGRO to Place("Ruchstuckstrasse 3, 8306 Brüttisellen", 47.41881, 8.62974),
            Shop.MIGROS to Place("Zürichstrasse 20, 8610 Uster", 47.34999, 8.71513),
            Shop.COOP to Place("Bankstrasse, 8610 Uster", 47.35165, 8.71612),
            Shop.ALDI to Place("Industriepark 10, 8610 Uster", 47.35799, 8.70795),
            Shop.LIDL to Place("Gschwaderstrasse 24, 8610 Uster", 47.35675, 8.71092),
            Shop.DENNER to Place("Zürichstrasse 20, 8610 Uster", 47.35027, 8.71544),
            Shop.OTTOS to Place("Büelstrasse 40, 8604 Volketswil", 47.39445, 8.65951),
            Shop.VOLG to Place("Krämerackerstrasse 22, 8610 Uster", 47.34971, 8.70849)
        )
    }
}

object Travel {

    /** Adresse -> Koordinaten über OpenStreetMap Nominatim (max. 1 Anfrage/s, darum nur beim Speichern). */
    suspend fun geocode(address: String): Place? {
        val q = URLEncoder.encode(address, "UTF-8")
        val body = Http.get("https://nominatim.openstreetmap.org/search?q=$q&format=jsonv2&limit=1&countrycodes=ch").body
        val hit = (Http.json.parseToJsonElement(body) as? JsonArray)?.firstOrNull() ?: return null
        val lat = hit.str("lat")?.toDoubleOrNull() ?: return null
        val lon = hit.str("lon")?.toDoubleOrNull() ?: return null
        return Place(address, lat, lon)
    }

    /**
     * Fahrzeiten mit dem Auto zwischen Startort und allen Läden (OSRM-Demo-Server,
     * eine einzige Anfrage). Ist der Server nicht erreichbar, wird aus der Luftlinie
     * geschätzt (Umwegfaktor 1.4, 40 km/h).
     */
    suspend fun times(home: Place, shops: Map<Shop, Place>): Pair<TravelTimes, Boolean> {
        val nodes: List<Shop?> = listOf<Shop?>(null) + shops.keys
        val places = listOf(home) + shops.values
        val matrix = try {
            val coords = places.joinToString(";") { String.format(Locale.ROOT, "%.5f,%.5f", it.lon, it.lat) }
            val body = Http.get("https://router.project-osrm.org/table/v1/driving/$coords?annotations=duration").body
            val rows = Http.json.parseToJsonElement(body).arr("durations")
                ?: throw ShopException("OSRM: keine Fahrzeiten")
            rows.map { r -> r.jsonArray.map { (it.jsonPrimitive.doubleOrNull ?: throw ShopException("OSRM: Lücke")) / 60 } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null // Server weg oder Antwort unbrauchbar: Luftlinie schätzen
        }
        val estimated = matrix == null
        val m = matrix ?: places.map { a -> places.map { b -> crowMinutes(a, b) } }
        val times = TravelTimes { from, to -> m[nodes.indexOf(from)][nodes.indexOf(to)] }
        return times to estimated
    }

    private fun crowMinutes(a: Place, b: Place): Double {
        val r = 6371.0
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
        val km = 2 * r * asin(sqrt(h))
        return km * 1.4 / 40 * 60
    }
}
