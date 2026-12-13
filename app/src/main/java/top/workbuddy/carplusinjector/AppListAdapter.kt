package top.workbuddy.carplusinjector

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.Switch
import android.widget.TextView
import top.workbuddy.carplusinjector.model.AppInfo

/**
 * Framework-widgets list adapter (ListView/BaseAdapter): icon + name + version + switch per row.
 */
class AppListAdapter(
    private var apps: List<AppInfo>,
    private val listener: OnSwitchChangedListener
) : BaseAdapter() {

    interface OnSwitchChangedListener {
        fun onSwitchChanged(packageName: String, isChecked: Boolean)
    }

    fun updateList(newList: List<AppInfo>) {
        apps = newList
        notifyDataSetChanged()
    }

    override fun getCount(): Int = apps.size

    override fun getItem(position: Int): Any? = apps[position]

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app, parent, false)
        val app = apps[position]

        val icon = view.findViewById<ImageView>(R.id.app_icon)
        val appName = view.findViewById<TextView>(R.id.app_name)
        val versionName = view.findViewById<TextView>(R.id.app_version)
        val appSwitch = view.findViewById<Switch>(R.id.app_switch)

        icon.setImageDrawable(app.icon)
        appName.text = app.appName
        versionName.text = app.versionName
        appSwitch.setOnCheckedChangeListener(null)
        appSwitch.isChecked = app.isEnabled
        appSwitch.setOnCheckedChangeListener { _, isChecked ->
            listener.onSwitchChanged(app.packageName, isChecked)
        }
        return view
    }
}
