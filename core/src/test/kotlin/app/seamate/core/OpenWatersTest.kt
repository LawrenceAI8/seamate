package app.seamate.core

import app.seamate.core.geo.*
import app.seamate.core.source.OpenWaters
import kotlin.test.*

/** The samples were recorded from the live service on 26 December 2026. */
class OpenWatersTest {
    private fun event(type: String, message: String, mmsi: Int = 244013126) = OpenWaters.event("""{"type":"event","time":"2026-12-26T16:45:10.612Z","mmsi":$mmsi,"msg_type":"$type","lat":52.4,"lon":4.8,"message":$message}""")

    @Test fun position() {
        val v = event("PositionReport", """{"MessageID":3,"UserID":244013126,"Valid":true,"NavigationalStatus":15,"RateOfTurn":-127,"Sog":5,"Longitude":4.866136,"Latitude":52.412556,"Cog":340.3,"TrueHeading":331}""")!!
        assertEquals(LatLon(52.412556, 4.866136), v.pos); assertEquals(5.0, v.sog); assertEquals(340.3, v.cog); assertEquals(331, v.heading); assertNull(v.nav); assertEquals(1798303510612, v.posMs)
    }

    @Test fun `missing values are not numbers`() {
        val v = event("StandardClassBPositionReport", """{"Sog":102.3,"Longitude":4.4,"Latitude":51.2,"Cog":360,"TrueHeading":511}""")!!
        assertNull(v.sog); assertNull(v.cog); assertNull(v.heading)
        assertNull(event("PositionReport", """{"Sog":0,"Longitude":181,"Latitude":91,"Cog":360,"TrueHeading":511}"""))
    }

    @Test fun `voyage details`() {
        val v = event("ShipStaticData", """{"ImoNumber":9940112,"CallSign":"OT4283","Name":"OP STROOM","Type":69,"Dimension":{"A":30,"B":0,"C":0,"D":9},"Eta":{"Month":1,"Day":1,"Hour":0,"Minute":0},"MaximumStaticDraught":2,"Destination":"VEERDIENST ST ANNA@@@"}""")!!
        assertNull(v.pos); assertEquals("OP STROOM", v.name); assertEquals(30, v.length); assertEquals(9, v.beam); assertEquals(2.0, v.draught); assertEquals("VEERDIENST ST ANNA", v.destination); assertEquals("01-01 00:00", v.eta)
        val empty = event("ShipStaticData", """{"ImoNumber":0,"CallSign":"@@@@@@@","Name":"","Type":0,"Dimension":{"A":0,"B":0,"C":0,"D":0},"Eta":{"Month":0,"Day":0,"Hour":24,"Minute":60},"MaximumStaticDraught":0,"Destination":"@@@@BEN"}""")!!
        assertEquals(app.seamate.core.ship.Vessel(244013126, type = 0), empty)
    }

    @Test fun `split details of small craft`() {
        val v = event("StaticDataReport", """{"PartNumber":true,"ReportA":{"Valid":false,"Name":"WRONG"},"ReportB":{"Valid":true,"ShipType":37,"CallSign":"PD7354","Dimension":{"A":8,"B":3,"C":2,"D":2}}}""")!!
        assertNull(v.name); assertEquals(37, v.type); assertEquals("PD7354", v.callsign); assertEquals(11, v.length); assertEquals(4, v.beam)
    }

    @Test fun `other things are left out`() {
        assertNull(event("BaseStationReport", "{}", 2275120)); assertNull(event("PositionReport", """{"Latitude":1,"Longitude":1}""", 992356242)); assertNull(event("DataLinkManagementMessage", "{}"))
        assertNull(OpenWaters.event("""{"type":"welcome","limits":{"area":100}}""")); assertEquals("area too large", OpenWaters.error("""{"type":"error","message":"area too large"}""")); assertNull(OpenWaters.error("""{"type":"ack"}"""))
    }

    @Test fun snapshot() {
        val c = OpenWaters.json.decodeFromString<OpenWaters.Collection>("""{"attribution":{},"features":[
            {"geometry":{"coordinates":[3.8196,51.9947],"type":"Point"},"id":232063671,"properties":{"beam":31,"callsign":"MSUF4","cog":82.6,"destination":"NLRTM","draught":7.4,"eta":"12-26 16:30","flag":"GB","heading":91,"imo":9780665,"kind":"vessel","length":178,"mmsi":232063671,"name":"CMA CGM JANE","nav_status":0,"seen":"2026-12-26T16:43:07Z","sog":10.2,"type":74},"type":"Feature"},
            {"geometry":{"coordinates":[1.6,50.6],"type":"Point"},"id":2275120,"properties":{"kind":"base","mmsi":2275120,"seen":"2026-12-26T16:43:07Z"},"type":"Feature"}],"type":"FeatureCollection"}""")
        val v = c.features.mapNotNull(OpenWaters::vessel).single()
        assertEquals("CMA CGM JANE", v.name); assertEquals(LatLon(51.9947, 3.8196), v.pos); assertEquals(9780665, v.imo); assertEquals(178, v.length); assertEquals("GB", v.flag)
    }

    @Test fun `details with registered facts and photo`() {
        val d = OpenWaters.details(OpenWaters.json.decodeFromString("""{"geometry":{"coordinates":[-17.55,22.1],"type":"Point"},"properties":{"imo":9811000,"kind":"vessel","mmsi":636026627,"name":"EVER GIVEN","seen":"2026-12-26T14:34:34Z",
            "particulars":{"ship_type":"container ship","builder":"Imabari Shipbuilding","year_built":2018,"gross_tonnage":219079,"deadweight":199692,"length":399.94,"image":"https://commons.wikimedia.org/wiki/File:EVER_GIVEN_%2849643352087%29_%28cropped%29.jpg"}}}"""))!!
        assertEquals(2018, d.particulars?.built); assertEquals("https://commons.wikimedia.org/wiki/Special:FilePath/EVER_GIVEN_%2849643352087%29_%28cropped%29.jpg?width=960", d.particulars?.photo?.url)
        assertNull(OpenWaters.details(OpenWaters.json.decodeFromString("""{"geometry":null,"properties":{"mmsi":636026627,"kind":"vessel"}}"""))!!.vessel.pos)
    }

    @Test fun tracks() {
        fun t(s: String) = OpenWaters.track(OpenWaters.json.decodeFromString(s))
        assertEquals(2, t("""{"geometry":{"coordinates":[[-18.0,15.5],[-18.1,15.9]],"type":"LineString"},"properties":{"times":["2026-12-25T17:20:28Z","2026-12-25T18:35:04Z"]}}""").size)
        assertEquals(LatLon(15.5, -18.0), t("""{"geometry":{"coordinates":[-18.0,15.5],"type":"Point"},"properties":{"times":["2026-12-25T17:20:28Z"]}}""").single().pos)
        assertTrue(t("""{"geometry":null,"properties":{"times":[]}}""").isEmpty())
    }

    @Test fun subscription() = assertEquals("""{"type":"subscribe","bbox":[[50.0,0.0,55.0,10.0]]}""", OpenWaters.subscribe(listOf(Box(50.0, 0.0, 55.0, 10.0))))
}
