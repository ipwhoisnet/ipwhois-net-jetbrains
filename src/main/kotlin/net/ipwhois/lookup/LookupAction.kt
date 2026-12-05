package net.ipwhois.lookup

import com.intellij.ide.BrowserUtil
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.InputValidator
import com.intellij.openapi.ui.Messages
import java.awt.datatransfer.StringSelection

/** "Look Up IP or Domain": works on the selection, or asks when nothing usable is selected. */
class LookupAction : AnAction() {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project
        val selected = e.getData(CommonDataKeys.EDITOR)?.selectionModel?.selectedText ?: ""
        var query = IpText.cleanQuery(selected)
        if (query.isEmpty()) {
            val typed = Messages.showInputDialog(
                project,
                "IP address, domain or URL:",
                "IPWHOIS.net Lookup",
                null,
                selected.trim().take(300),
                object : InputValidator {
                    override fun checkInput(s: String?) = IpText.cleanQuery(s).isNotEmpty()
                    override fun canClose(s: String?) = checkInput(s)
                },
            ) ?: return
            query = IpText.cleanQuery(typed)
        }
        if (IpText.isIp(query) && !IpText.isPublic(query)) {
            notify(project, "$query is a private or reserved address. There is nothing public to look up.", NotificationType.INFORMATION)
            return
        }
        object : Task.Backgroundable(project, "IPWHOIS.net: looking up $query", true) {
            override fun run(indicator: ProgressIndicator) {
                try {
                    val r = LookupClient.lookup(query, IpwhoisSettings.get().apiKey, IpwhoisSettings.version)
                    show(project, r)
                } catch (ex: LookupException) {
                    notify(project, ex.message ?: "The lookup failed.", NotificationType.WARNING)
                }
            }
        }.queue()
    }

    private fun show(project: Project?, r: LookupResult) {
        val n = NotificationGroupManager.getInstance().getNotificationGroup(GROUP)
            .createNotification(r.title, r.lines.joinToString("<br>") { com.intellij.openapi.util.text.StringUtil.escapeXmlEntities(it) }, NotificationType.INFORMATION)
        n.addAction(NotificationAction.createSimple("Open full report") { BrowserUtil.browse(r.reportUrl) })
        n.addAction(NotificationAction.createSimple("Copy") {
            CopyPasteManager.getInstance().setContents(StringSelection(r.title + "\n" + r.lines.joinToString("\n")))
        })
        n.notify(project)
    }

    private fun notify(project: Project?, text: String, type: NotificationType) {
        NotificationGroupManager.getInstance().getNotificationGroup(GROUP)
            .createNotification("IPWHOIS.net", com.intellij.openapi.util.text.StringUtil.escapeXmlEntities(text), type)
            .notify(project)
    }

    companion object {
        const val GROUP = "IPWHOIS.net"
    }
}
