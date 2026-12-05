package net.ipwhois.lookup

import com.intellij.credentialStore.CredentialAttributes
import com.intellij.credentialStore.Credentials
import com.intellij.credentialStore.generateServiceName
import com.intellij.ide.passwordSafe.PasswordSafe
import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service
import com.intellij.openapi.extensions.PluginId
import com.intellij.openapi.options.Configurable
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPasswordField
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.UIUtil
import javax.swing.JComponent
import javax.swing.JPanel

@Service(Service.Level.APP)
@State(name = "IpwhoisSettings", storages = [Storage("ipwhois-net.xml")])
class IpwhoisSettings : PersistentStateComponent<IpwhoisSettings.State> {
    class State {
        var hover: Boolean = true
    }

    private var state = State()

    override fun getState(): State = state
    override fun loadState(s: State) { state = s }

    var hover: Boolean
        get() = state.hover
        set(v) { state.hover = v }

    /** Read from the IDE password store. Can be slow, so call it off the UI thread when you can. */
    var apiKey: String
        get() = PasswordSafe.instance.getPassword(KEY) ?: ""
        set(v) {
            PasswordSafe.instance.set(KEY, if (v.isBlank()) null else Credentials("api-key", v.trim()))
        }

    companion object {
        const val PLUGIN_ID = "net.ipwhois.lookup"
        private val KEY = CredentialAttributes(generateServiceName("IPWHOIS.net", "api-key"))

        fun get(): IpwhoisSettings = service()

        val version: String
            get() = PluginManagerCore.getPlugin(PluginId.getId(PLUGIN_ID))?.version ?: "0"
    }
}

class IpwhoisConfigurable : Configurable {
    private var hover: JBCheckBox? = null
    private var key: JBPasswordField? = null

    override fun getDisplayName(): String = "IPWHOIS.net"

    override fun createComponent(): JComponent {
        val h = JBCheckBox("Show network, location and blacklist status when hovering a public IP address")
        val k = JBPasswordField().apply { columns = 36 }
        hover = h
        key = k
        val note = JBLabel(
            "<html>Optional. Without a key you get 200 free lookups a day. A free key from " +
                "ipwhois.net/account/api gives 1,000.<br>Private and reserved addresses are never sent.</html>"
        ).apply { componentStyle = UIUtil.ComponentStyle.SMALL; fontColor = UIUtil.FontColor.BRIGHTER }
        return FormBuilder.createFormBuilder()
            .addComponent(h)
            .addLabeledComponent("API key:", k)
            .addComponentToRightColumn(note)
            .addComponentFillVertically(JPanel(), 0)
            .panel
    }

    override fun isModified(): Boolean {
        val s = IpwhoisSettings.get()
        return hover?.isSelected != s.hover || String(key?.password ?: CharArray(0)) != s.apiKey
    }

    override fun apply() {
        val s = IpwhoisSettings.get()
        s.hover = hover?.isSelected ?: true
        s.apiKey = String(key?.password ?: CharArray(0))
    }

    override fun reset() {
        val s = IpwhoisSettings.get()
        hover?.isSelected = s.hover
        key?.text = s.apiKey
    }

    override fun disposeUIResources() {
        hover = null
        key = null
    }
}
