package com.budgetpulse.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.lifecycle.viewmodel.compose.viewModel
import com.arb.listener.ListenerArb
import com.arb.listener.data.InstalledAppsRepository
import com.arb.listener.ui.AutomaticScannerContent
import com.arb.listener.ui.BankAppPickerViewModel
import com.budgetpulse.app.ui.common.ScreenScaffold

@Composable
fun AutomaticScanner(widthClass: WindowWidthSizeClass) {
    val context = LocalContext.current
    val pickerVm: BankAppPickerViewModel = viewModel(
        key = "automatic-scanner",
        factory = BankAppPickerViewModel.factory(
            InstalledAppsRepository(context.applicationContext),
            ListenerArb.monitoredAppRepository
        )
    )

    ScreenScaffold(title = "Automatic Scanner") {
        AutomaticScannerContent(
            viewModel = pickerVm,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = if (widthClass == WindowWidthSizeClass.Compact) 720.dp else 960.dp)
                .padding(horizontal = 8.dp)
        )
    }
}
