package app.orbit.wear

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.MonochromaticImageComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.launch

/** Kachel „Orbit Suche“: ein großer Mikrofon-Knopf, startet sofort die Sprachsuche. */
class SearchTile : TileService() {
    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val launch = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName("app.orbit.wear.MainActivity")
                    .addKeyToExtraMapping("route", ActionBuilders.stringExtra("voice"))
                    .build(),
            ).build()
        val click = ModifiersBuilders.Clickable.Builder().setId("voice").setOnClick(launch).build()
        val button = LayoutElementBuilders.Box.Builder()
            .setWidth(dp(120f)).setHeight(dp(120f))
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(click)
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(0xFF8CCBFF.toInt()))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(60f)).build())
                            .build(),
                    ).build(),
            )
            .addContent(text("Suchen", 18f, 0xFF06152B.toInt(), true))
            .build()
        val col = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(text("ORBIT", 12f, 0xFF7F93AD.toInt(), true))
            .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(10f)).build())
            .addContent(button)
            .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(10f)).build())
            .addContent(text("Tippen und sprechen", 13f, 0xFFFFFFFF.toInt(), true))
            .build()
        val root = LayoutElementBuilders.Box.Builder()
            .setWidth(expand()).setHeight(expand())
            .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(click).build())
            .addContent(col).build()
        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion("1")
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(root))
            .build()
        return Futures.immediateFuture(tile)
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion("1").build())

    private fun text(t: String, size: Float, color: Int, bold: Boolean) =
        LayoutElementBuilders.Text.Builder().setText(t)
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder().setSize(androidx.wear.protolayout.DimensionBuilders.sp(size))
                    .setColor(argb(color))
                    .setWeight(if (bold) LayoutElementBuilders.FONT_WEIGHT_BOLD else LayoutElementBuilders.FONT_WEIGHT_NORMAL)
                    .build(),
            ).build()
}

/** Komplikation fürs Zifferblatt: Mikrofon, ein Tipp öffnet die Sprachsuche. */
class SearchComplication : SuspendingComplicationDataSourceService() {
    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type)

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? = build(request.complicationType)

    private fun build(type: ComplicationType): ComplicationData? {
        val pi = PendingIntent.getActivity(
            this, 50,
            Intent(this, MainActivity::class.java).putExtra("route", "voice")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val img = MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_mic)).build()
        val desc = PlainComplicationText.Builder("Orbit Suche").build()
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(PlainComplicationText.Builder("Suche").build(), desc)
                .setMonochromaticImage(img).setTapAction(pi).build()
            ComplicationType.MONOCHROMATIC_IMAGE -> MonochromaticImageComplicationData.Builder(img, desc).setTapAction(pi).build()
            else -> null
        }
    }
}

/** Kachel „Orbit Stundenplan“: laufende oder nächste Stunde, Raum, Restminuten, danach. */
class TimetableTile : TileService() {
    companion object { @Volatile private var lastAsk = 0L }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        TT.load(this)
        // Ab und zu frische Daten vom Galaxy holen; die Kachel aktualisiert sich, sobald sie ankommen.
        if (System.currentTimeMillis() - lastAsk > 20 * 60_000L) {
            lastAsk = System.currentTimeMillis()
            val app = applicationContext
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { PhoneLink.send(app, "/orbit/tt/get") }
        }
        val now = java.time.LocalTime.now()
        val nowMin = now.hour * 60 + now.minute
        val info = currentLesson(TT.json, nowMin)
        val launch = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName("app.orbit.wear.MainActivity")
                    .addKeyToExtraMapping("route", ActionBuilders.stringExtra("plan"))
                    .build(),
            ).build()
        val click = ModifiersBuilders.Clickable.Builder().setId("plan").setOnClick(launch).build()
        val col = LayoutElementBuilders.Column.Builder().setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
        fun txt(t: String, size: Float, color: Int, bold: Boolean) = LayoutElementBuilders.Text.Builder().setText(t).setMaxLines(1)
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder().setSize(androidx.wear.protolayout.DimensionBuilders.sp(size))
                    .setColor(argb(color))
                    .setWeight(if (bold) LayoutElementBuilders.FONT_WEIGHT_BOLD else LayoutElementBuilders.FONT_WEIGHT_NORMAL).build(),
            ).build()
        fun gap(h: Float) = LayoutElementBuilders.Spacer.Builder().setHeight(dp(h)).build()
        if (info == null) {
            col.addContent(txt("STUNDENPLAN", 11f, 0xFF7F93AD.toInt(), true))
            col.addContent(gap(8f))
            col.addContent(txt(if (TT.json == null) "Tippen zum Laden" else "Heute frei", 18f, 0xFFFFFFFF.toInt(), true))
        } else {
            val (l, next, running) = info
            col.addContent(txt((if (l.n.isNotEmpty()) "${l.n}. STUNDE" else if (running) "JETZT" else "ALS NÄCHSTES") + if (l.ro.isNotEmpty()) " · ${l.ro}" else "", 11f, 0xFF7F93AD.toInt(), true))
            col.addContent(gap(4f))
            col.addContent(txt(l.su, 22f, 0xFFFFFFFF.toInt(), true))
            col.addContent(gap(6f))
            val badge = LayoutElementBuilders.Box.Builder()
                .setModifiers(
                    ModifiersBuilders.Modifiers.Builder().setBackground(
                        ModifiersBuilders.Background.Builder().setColor(argb(0xFF8CCBFF.toInt()))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(18f)).build()).build(),
                    ).setPadding(ModifiersBuilders.Padding.Builder().setStart(dp(14f)).setEnd(dp(14f)).setTop(dp(6f)).setBottom(dp(6f)).build()).build(),
                )
                .addContent(
                    txt(
                        if (running) "noch ${l.e - nowMin} min" else "ab %02d:%02d".format(l.s / 60, l.s % 60),
                        16f, 0xFF06152B.toInt(), true,
                    ),
                ).build()
            col.addContent(badge)
            if (next != null) {
                col.addContent(gap(8f))
                col.addContent(txt("Danach " + next.su + if (next.ro.isNotEmpty()) " · ${next.ro}" else "", 12f, 0xFFB7DEFF.toInt(), false))
            }
        }
        val root = LayoutElementBuilders.Box.Builder()
            .setWidth(expand()).setHeight(expand())
            .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(click).build())
            .addContent(col.build()).build()
        return Futures.immediateFuture(
            TileBuilders.Tile.Builder()
                .setResourcesVersion("1")
                .setFreshnessIntervalMillis(60_000L)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(root))
                .build(),
        )
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion("1").build())
}
