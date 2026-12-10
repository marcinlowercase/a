package marcinlowercase.a

import android.app.Activity
import android.content.Intent
import android.os.Bundle

class LauncherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val gm = (application as CustomApplication).geckoManager

        when {
            intent?.action == "marcinlowercase.a.WEB_NOTIFICATION_CLICK" -> {
                val targetClass = MainActivity.resolveTargetForNotificationClick()
                val forwardIntent = Intent(this, targetClass).apply {
                    action = intent.action
                    intent.extras?.let { putExtras(it) }
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP
                    )
                }
                startActivity(forwardIntent)
            }

            intent?.getBooleanExtra("FROM_MEDIA_CONTROL", false) == true -> {
                val targetClass = MainActivity.resolveTargetForMediaControl(gm.getActiveMediaTabId())
                val forwardIntent = Intent(this, targetClass).apply {
                    action = Intent.ACTION_MAIN
                    putExtra("FROM_MEDIA_CONTROL", true)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(forwardIntent)
            }

            else -> {
                val targetClass = MainActivity.resolveTargetForBrowserLaunch(null)
                val forwardIntent = Intent(this, targetClass).apply {
                    action = Intent.ACTION_MAIN
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(forwardIntent)
            }
        }

        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
