package com.example.data.remote

import android.content.Context
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.cachemanager.CacheManager
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import java.io.File
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

enum class MapLayerType(val label: String, val shortLabel: String) {
    STREET("Street Detail", "Street"),
    ESRI_STREET("Esri Roads", "Roads"),
    SATELLITE("Satellite Aerial", "Sat"),
    TERRAIN("Topo Terrain", "Topo"),
    GOOGLE_LIVE("Google Live", "Google")
}

object OsmTileCacheHelper {

    /**
     * Crisp Google-style keyless street tiles (CartoDB Voyager) that do not return 403/404
     * like tile.openstreetmap.org does for mobile apps. Supports industrial zoom up to Z20.
     */
    val VOYAGER_TILE_SOURCE: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "CartoVoyager",
        0,
        20,
        256,
        ".png",
        arrayOf(
            "https://a.basemaps.cartocdn.com/rastertiles/voyager/",
            "https://b.basemaps.cartocdn.com/rastertiles/voyager/",
            "https://c.basemaps.cartocdn.com/rastertiles/voyager/",
            "https://d.basemaps.cartocdn.com/rastertiles/voyager/"
        ),
        "© OpenStreetMap contributors © CARTO"
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return baseUrl +
                MapTileIndex.getZoom(pMapTileIndex) + "/" +
                MapTileIndex.getX(pMapTileIndex) + "/" +
                MapTileIndex.getY(pMapTileIndex) + mImageFilenameEnding
        }
    }

    /**
     * Secondary keyless street map tile source (ArcGIS World Street Map uses z/y/x order).
     * Rich commercial/industrial road labels and highway exits.
     */
    val ARCGIS_STREET_TILE_SOURCE: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "ArcGISStreet",
        0,
        19,
        256,
        "",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/"),
        "Tiles © Esri"
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return baseUrl +
                MapTileIndex.getZoom(pMapTileIndex) + "/" +
                MapTileIndex.getY(pMapTileIndex) + "/" +
                MapTileIndex.getX(pMapTileIndex)
        }
    }

    /**
     * High-resolution keyless satellite/aerial imagery (Esri World Imagery, z/y/x order).
     */
    val ARCGIS_SATELLITE_TILE_SOURCE: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "ArcGISSatellite",
        0,
        19,
        256,
        "",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
        "Tiles © Esri, Maxar, Earthstar Geographics"
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return baseUrl +
                MapTileIndex.getZoom(pMapTileIndex) + "/" +
                MapTileIndex.getY(pMapTileIndex) + "/" +
                MapTileIndex.getX(pMapTileIndex)
        }
    }

    /**
     * Detailed topographic terrain tile source for highways, elevation, and outdoor planning.
     */
    val OPENTOPO_DETAIL_TILE_SOURCE: OnlineTileSourceBase = object : OnlineTileSourceBase(
        "OpenTopoDetail",
        0,
        17,
        256,
        ".png",
        arrayOf(
            "https://a.tile.opentopomap.org/",
            "https://b.tile.opentopomap.org/",
            "https://c.tile.opentopomap.org/"
        ),
        "© OpenStreetMap contributors, SRTM | OpenTopoMap"
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return baseUrl +
                MapTileIndex.getZoom(pMapTileIndex) + "/" +
                MapTileIndex.getX(pMapTileIndex) + "/" +
                MapTileIndex.getY(pMapTileIndex) + mImageFilenameEnding
        }
    }

    fun tileSourceFor(layer: MapLayerType): OnlineTileSourceBase = when (layer) {
        MapLayerType.ESRI_STREET -> ARCGIS_STREET_TILE_SOURCE
        MapLayerType.SATELLITE -> ARCGIS_SATELLITE_TILE_SOURCE
        MapLayerType.TERRAIN -> OPENTOPO_DETAIL_TILE_SOURCE
        else -> VOYAGER_TILE_SOURCE
    }

    fun initialize(context: Context, quotaMb: Int = 500) {
        val cfg = Configuration.getInstance()
        cfg.userAgentValue = "RoamScout/1.0 Android"
        val baseDir = File(context.filesDir, "osmdroid").apply { mkdirs() }
        val cacheDir = File(baseDir, "tiles").apply { mkdirs() }
        cfg.osmdroidBasePath = baseDir
        cfg.osmdroidTileCache = cacheDir
        cfg.tileFileSystemCacheMaxBytes = quotaMb.toLong() * 1024L * 1024L
        cfg.tileFileSystemCacheTrimBytes = (quotaMb.toLong() * 9L / 10L) * 1024L * 1024L
        cfg.expirationOverrideDuration = 1000L * 60L * 60L * 24L * 14L // 14-day offline cache TTL
    }

    fun boundingBoxForRadius(centerLat: Double, centerLon: Double, radiusKm: Double): BoundingBox {
        val latDelta = radiusKm / 111.0
        val lonDelta = radiusKm / (111.0 * cos(Math.toRadians(centerLat)).coerceAtLeast(0.1))
        return BoundingBox(
            (centerLat + latDelta).coerceIn(-85.0, 85.0),
            (centerLon + lonDelta).coerceIn(-180.0, 180.0),
            (centerLat - latDelta).coerceIn(-85.0, 85.0),
            (centerLon - lonDelta).coerceIn(-180.0, 180.0)
        )
    }

    fun estimateTileCount(box: BoundingBox, minZoom: Int, maxZoom: Int): Int {
        var total = 0
        for (z in minZoom..maxZoom) {
            val n = 2.0.pow(z.toDouble())
            val xMin = ((box.lonWest + 180.0) / 360.0 * n).toInt()
            val xMax = ((box.lonEast + 180.0) / 360.0 * n).toInt()
            val yMin = latToTileY(box.latNorth, n)
            val yMax = latToTileY(box.latSouth, n)
            total += ((xMax - xMin + 1).coerceAtLeast(1) * (yMax - yMin + 1).coerceAtLeast(1))
        }
        return total.coerceAtMost(2500)
    }

    private fun latToTileY(latDeg: Double, n: Double): Int {
        val latRad = Math.toRadians(latDeg.coerceIn(-85.05, 85.05))
        return ((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / Math.PI) / 2.0 * n).toInt()
    }

    fun currentTileCacheBytes(): Long {
        return runCatching {
            val writer = SqlTileWriter()
            val size = writer.size
            writer.onDetach()
            size
        }.getOrDefault(0L)
    }

    fun clearTileCache(context: Context): Boolean {
        return runCatching {
            val writer = SqlTileWriter()
            writer.purgeCache()
            writer.onDetach()
            File(context.filesDir, "osmdroid/tiles").deleteRecursively()
            File(context.filesDir, "osmdroid/tiles").mkdirs()
            true
        }.getOrDefault(false)
    }

    fun downloadTilesForArea(
        context: Context,
        box: BoundingBox,
        minZoom: Int,
        maxZoom: Int,
        tileSource: OnlineTileSourceBase = VOYAGER_TILE_SOURCE,
        onProgress: (done: Int, total: Int) -> Unit,
        onComplete: (errors: Int) -> Unit
    ) {
        val tempMap = MapView(context).apply {
            setTileSource(tileSource)
        }
        val manager = CacheManager(tempMap)
        val total = manager.possibleTilesInArea(box, minZoom, maxZoom).coerceAtMost(2000)
        onProgress(0, total)
        manager.downloadAreaAsyncNoUI(
            context,
            box,
            minZoom,
            maxZoom,
            object : CacheManager.CacheManagerCallback {
                override fun onTaskComplete() {
                    tempMap.onDetach()
                    onComplete(0)
                }

                override fun updateProgress(progress: Int, currentZoomLevel: Int, zoomMin: Int, zoomMax: Int) {
                    onProgress(progress.coerceAtMost(total), total)
                }

                override fun downloadStarted() {}

                override fun setPossibleTilesInArea(total: Int) {
                    onProgress(0, total)
                }

                override fun onTaskFailed(errors: Int) {
                    tempMap.onDetach()
                    onComplete(errors)
                }
            }
        )
    }
}
