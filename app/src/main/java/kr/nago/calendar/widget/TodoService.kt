package kr.nago.calendar.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import kr.nago.calendar.R
import kr.nago.calendar.data.Agenda
import kr.nago.calendar.data.Fmt
import java.time.LocalDate

/** 위젯 안에서 스크롤되는 할일 목록 */
class TodoService : RemoteViewsService() {
    override fun onGetViewFactory(i: Intent): RemoteViewsFactory = TodoFactory(applicationContext, i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))
}

class TodoFactory(private val ctx: Context, private val id: Int, private val kind: Widgets.Kind? = null) : RemoteViewsService.RemoteViewsFactory {
    private var lines: List<Agenda.Line> = emptyList()
    private var scene: Scene? = null

    override fun onCreate() {}
    override fun onDestroy() {}
    override fun onDataSetChanged() {
        lines = Agenda.widget(LocalDate.now(), Widgets.day(id)).take(60)
        val cls = AppWidgetManager.getInstance(ctx).getAppWidgetInfo(id)?.provider?.className
        scene = Scene(ctx, kind ?: Widgets.ALL.firstOrNull { it.cls.name == cls } ?: Widgets.ALL[3], id)
    }
    override fun getCount() = lines.size
    override fun getViewAt(n: Int): RemoteViews? {
        val s = scene ?: return null; val w = Widgets.size(ctx, Widgets.ALL[3], id).width - 2 * Widgets.PAD - 12
        return when (val l = lines.getOrNull(n) ?: return null) {
            is Agenda.Line.Head -> RemoteViews(ctx.packageName, R.layout.w_rowhead).apply { setImageViewBitmap(R.id.row_img, s.art.head(w, l.text)); setContentDescription(R.id.row, l.text) }
            is Agenda.Line.Item -> RemoteViews(ctx.packageName, R.layout.w_row).apply {
                setImageViewBitmap(R.id.row_img, s.art.row(w, l.o, l.late))
                setContentDescription(R.id.row_tap, "${l.o.ev.title} ${Fmt.sub(l.o, l.late)} ${if (l.o.done) "완료됨" else "완료하기"}")
                setOnClickFillInIntent(R.id.row_tap, Intent().putExtra("ref", l.o.ref))
            }
        }
    }
    override fun getLoadingView(): RemoteViews? = RemoteViews(ctx.packageName, R.layout.w_rowhead)
    override fun getViewTypeCount() = 2
    override fun getItemId(n: Int) = (lines.getOrNull(n) as? Agenda.Line.Item)?.o?.ref?.hashCode()?.toLong() ?: n.toLong()
    override fun hasStableIds() = false
}
