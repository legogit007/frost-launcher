package app.frostlauncher.system

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build

/**
 * The TV's own home screen, when Android sends Home there even though Frost holds the Home role.
 *
 * Some TVs rank their own launcher above any launcher the user picks, so Android starts it at
 * boot and for every Home intent. Only the Home button service can then bring Frost forward.
 */
data class StockHome(val packageName: String, val activityName: String) {

    companion object {

        /** Android's chooser, shown while no launcher has been picked. */
        private const val CHOOSER_PACKAGE = "android"

        /** The TV's own home screen if Home goes to it rather than to Frost, else null. */
        fun resolve(context: Context): StockHome? {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val packageManager = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.resolveActivity(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                )
            } else {
                packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }?.activityInfo ?: return null
            return of(info, ownPackage = context.packageName)
        }

        /**
         * The stock home that [info] (what Home resolves to) names, or null when Home already
         * reaches Frost or Android would ask which launcher to use.
         */
        internal fun of(info: ActivityInfo, ownPackage: String): StockHome? =
            of(info.packageName, info.targetActivity ?: info.name, ownPackage)

        internal fun of(packageName: String, activityName: String, ownPackage: String): StockHome? =
            when (packageName) {
                ownPackage, CHOOSER_PACKAGE -> null
                else -> StockHome(packageName, activityName)
            }
    }
}
