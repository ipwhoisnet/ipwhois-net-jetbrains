package net.ipwhois.lookup

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.EditorMouseEvent
import com.intellij.openapi.editor.event.EditorMouseEventArea
import com.intellij.openapi.editor.event.EditorMouseMotionListener
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.ui.MessageType
import com.intellij.openapi.ui.popup.Balloon
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.text.StringUtil
import com.intellij.ui.awt.RelativePoint
import com.intellij.util.Alarm
import java.awt.Point
import javax.swing.event.HyperlinkEvent

class IpHoverStartup : ProjectActivity {
    override suspend fun execute(project: Project) {
        service<IpHoverService>().install()
    }
}

/** Watches the mouse in every editor and console and shows a small card when it rests on a public IP. */
@Service(Service.Level.APP)
class IpHoverService : Disposable {
    private var installed = false
    private val alarm = Alarm(Alarm.ThreadToUse.SWING_THREAD, this)
    private var pending: Pair<Editor, String>? = null
    private var shown: Pair<String, Balloon>? = null

    @Synchronized
    fun install() {
        if (installed) return
        installed = true
        EditorFactory.getInstance().eventMulticaster.addEditorMouseMotionListener(object : EditorMouseMotionListener {
            override fun mouseMoved(e: EditorMouseEvent) = onMove(e)
        }, this)
    }

    private fun onMove(e: EditorMouseEvent) {
        if (!IpwhoisSettings.get().hover || e.area != EditorMouseEventArea.EDITING_AREA) return clear()
        val editor = e.editor
        val point = e.mouseEvent.point
        val ip = ipUnder(editor, point)
        if (ip == null || !IpText.isPublic(ip)) return clear()
        if (shown?.first == ip && shown?.second?.isDisposed == false) return
        if (pending?.first == editor && pending?.second == ip) return
        clear()
        pending = editor to ip
        alarm.addRequest({ fetch(editor, ip, Point(point)) }, 450)
    }

    private fun ipUnder(editor: Editor, point: Point): String? {
        val pos = editor.xyToLogicalPosition(point)
        val doc = editor.document
        if (pos.line >= doc.lineCount) return null
        val start = doc.getLineStartOffset(pos.line)
        val end = doc.getLineEndOffset(pos.line)
        if (end - start > 4000) return null
        val back = editor.logicalPositionToXY(pos)
        if (kotlin.math.abs(back.x - point.x) > editor.lineHeight) return null
        return IpText.ipAt(doc.charsSequence.subSequence(start, end).toString(), pos.column)
    }

    private fun fetch(editor: Editor, ip: String, point: Point) {
        LookupClient.cached(ip)?.let { return show(editor, ip, point, html(it)) }
        ApplicationManager.getApplication().executeOnPooledThread {
            val text = try {
                html(LookupClient.lookup(ip, IpwhoisSettings.get().apiKey, IpwhoisSettings.version))
            } catch (ex: LookupException) {
                "<b>IPWHOIS.net</b><br>" + StringUtil.escapeXmlEntities(ex.message ?: "")
            }
            ApplicationManager.getApplication().invokeLater { show(editor, ip, point, text) }
        }
    }

    private fun show(editor: Editor, ip: String, point: Point, text: String) {
        if (pending?.first != editor || pending?.second != ip || editor.isDisposed) return
        if (!editor.contentComponent.isShowing) return
        pending = null
        val balloon = JBPopupFactory.getInstance()
            .createHtmlTextBalloonBuilder(text, MessageType.INFO) { ev ->
                if (ev.eventType == HyperlinkEvent.EventType.ACTIVATED && ev.description.startsWith("https://ipwhois.net/")) {
                    BrowserUtil.browse(ev.description)
                }
            }
            .setHideOnClickOutside(true)
            .setHideOnKeyOutside(true)
            .setHideOnAction(true)
            .setAnimationCycle(0)
            .setFadeoutTime(12000)
            .createBalloon()
        Disposer.register(this, balloon)
        balloon.show(RelativePoint(editor.contentComponent, point), Balloon.Position.above)
        shown = ip to balloon
    }

    private fun html(r: LookupResult): String {
        val sb = StringBuilder("<b>").append(StringUtil.escapeXmlEntities(r.title)).append("</b>")
        for (line in r.lines) sb.append("<br>").append(StringUtil.escapeXmlEntities(line))
        sb.append("<br><a href=\"").append(StringUtil.escapeXmlEntities(r.reportUrl)).append("\">Full report on IPWHOIS.net</a>")
        return sb.toString()
    }

    private fun clear() {
        alarm.cancelAllRequests()
        pending = null
        shown?.second?.hide()
        shown = null
    }

    override fun dispose() {
        clear()
    }

    companion object {
        fun get(): IpHoverService = service()
    }
}
