package com.budgetpulse.app.domain.logic

/** Exact package-name gate for explicitly enabled notification sources. */
object MonitoredPackageMatcher {
    fun isEnabled(packageName: String, enabledPackages: Set<String>): Boolean =
        packageName in enabledPackages
}
