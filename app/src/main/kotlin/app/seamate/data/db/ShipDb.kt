package app.seamate.data.db

import androidx.room.*
import androidx.room.Query
import app.seamate.core.geo.LatLon
import app.seamate.core.ship.*

/** What a ship says about itself, and its IMO number. This table is what makes later IMO searches free and instant. */
@Entity("vessel_static", indices = [Index("imo"), Index("name")])
data class StaticRow(@PrimaryKey val mmsi: Int, @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String?, val imo: Int?, val imoSure: Boolean, val callsign: String?, val type: Int?, val length: Int?, val beam: Int?,
                     val draught: Double?, val destination: String?, val eta: String?, val updatedMs: Long)

@Entity("last_position", indices = [Index("lat"), Index("ms")])
data class PositionRow(@PrimaryKey val mmsi: Int, val lat: Double, val lon: Double, val ms: Long, val sog: Double?, val cog: Double?, val heading: Int?, val nav: Int?)

/** Only for ships whose track the user asked for. */
@Entity("track_point", primaryKeys = ["mmsi", "ms"])
data class TrackRow(val mmsi: Int, val ms: Long, val lat: Double, val lon: Double)

data class ShipRow(@Embedded val facts: StaticRow, @Relation(parentColumn = "mmsi", entityColumn = "mmsi") val at: PositionRow?) {
    fun vessel() = Vessel(facts.mmsi, at?.let { LatLon(it.lat, it.lon) }, at?.ms ?: 0, at?.sog, at?.cog, at?.heading, at?.nav, facts.name, facts.imo, facts.callsign, facts.type, facts.length, facts.beam,
        facts.draught, facts.destination, facts.eta, facts.imoSure)
}

@Dao
abstract class ShipDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) protected abstract suspend fun add(rows: List<StaticRow>): List<Long>
    @Insert(onConflict = OnConflictStrategy.IGNORE) protected abstract suspend fun addPositions(rows: List<PositionRow>): List<Long>
    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun addTrack(rows: List<TrackRow>)

    // A missing value never replaces a known one, and a register's guess never replaces the number a ship sent itself.
    @Query("""UPDATE vessel_static SET name = COALESCE(:name, name), callsign = COALESCE(:callsign, callsign), type = COALESCE(NULLIF(:type, 0), type, :type), length = COALESCE(:length, length), beam = COALESCE(:beam, beam),
        draught = COALESCE(:draught, draught), destination = COALESCE(:destination, destination), eta = COALESCE(:eta, eta), updatedMs = :updatedMs,
        imo = CASE WHEN :imo IS NOT NULL AND (:imoSure OR NOT imoSure OR imo IS NULL) THEN :imo ELSE imo END,
        imoSure = CASE WHEN :imo IS NOT NULL AND (:imoSure OR NOT imoSure OR imo IS NULL) THEN :imoSure ELSE imoSure END WHERE mmsi = :mmsi""")
    protected abstract suspend fun refresh(mmsi: Int, name: String?, imo: Int?, imoSure: Boolean, callsign: String?, type: Int?, length: Int?, beam: Int?, draught: Double?, destination: String?, eta: String?, updatedMs: Long)

    @Query("UPDATE last_position SET lat = :lat, lon = :lon, ms = :ms, sog = :sog, cog = :cog, heading = :heading, nav = COALESCE(:nav, nav) WHERE mmsi = :mmsi AND ms <= :ms")
    protected abstract suspend fun move(mmsi: Int, lat: Double, lon: Double, ms: Long, sog: Double?, cog: Double?, heading: Int?, nav: Int?)

    @Transaction
    open suspend fun save(facts: List<StaticRow>, positions: List<PositionRow>) {
        add(facts).forEachIndexed { i, id -> if (id == -1L) facts[i].run { refresh(mmsi, name, imo, imoSure, callsign, type, length, beam, draught, destination, eta, updatedMs) } }
        addPositions(positions).forEachIndexed { i, id -> if (id == -1L) positions[i].run { move(mmsi, lat, lon, ms, sog, cog, heading, nav) } }
    }

    @Transaction @Query("SELECT * FROM vessel_static WHERE mmsi IN (:mmsis)") abstract suspend fun ships(mmsis: List<Int>): List<ShipRow>
    /** After a change of flag, one IMO number has several rows. The ship is the one that was heard last. */
    @Transaction @Query("SELECT * FROM vessel_static WHERE imo = :imo ORDER BY imoSure DESC, (SELECT ms FROM last_position p WHERE p.mmsi = vessel_static.mmsi) DESC, updatedMs DESC LIMIT 1") abstract suspend fun byImo(imo: Int): ShipRow?
    @Transaction @Query("SELECT * FROM vessel_static WHERE name LIKE :start ESCAPE '\\' OR name LIKE :word ESCAPE '\\' ORDER BY name LIKE :start ESCAPE '\\' DESC, name LIMIT 40") abstract suspend fun byName(start: String, word: String): List<ShipRow>
    /** [west] is larger than [east] across the date line. */
    @Transaction @Query("""SELECT * FROM vessel_static WHERE mmsi IN (SELECT mmsi FROM last_position WHERE lat BETWEEN :south AND :north
        AND ((:west <= :east AND lon BETWEEN :west AND :east) OR (:west > :east AND (lon >= :west OR lon <= :east))) ORDER BY ms DESC LIMIT :limit)""")
    abstract suspend fun inside(south: Double, west: Double, north: Double, east: Double, limit: Int): List<ShipRow>
    @Query("SELECT * FROM track_point WHERE mmsi = :mmsi AND ms >= :sinceMs ORDER BY ms") abstract suspend fun track(mmsi: Int, sinceMs: Long): List<TrackRow>

    @Query("DELETE FROM last_position WHERE ms < :beforeMs") abstract suspend fun forgetPositions(beforeMs: Long)
    @Query("DELETE FROM track_point WHERE ms < :beforeMs") abstract suspend fun forgetTracks(beforeMs: Long)
}

@Database([StaticRow::class, PositionRow::class, TrackRow::class], version = 1)
abstract class ShipDb : RoomDatabase() { abstract fun ships(): ShipDao }
