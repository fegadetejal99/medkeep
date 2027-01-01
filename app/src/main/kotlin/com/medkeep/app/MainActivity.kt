package com.medkeep.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.medkeep.app.data.UiPreferences
import com.medkeep.app.notifications.MedicineNotificationHelper
import com.medkeep.app.notifications.ReminderScheduler
import com.medkeep.app.workers.TemporaryMedicineExpiryWorker
import com.medkeep.app.ui.MedKeepApp
import com.medkeep.app.ui.main.MedKeepViewModel
import com.medkeep.app.ui.theme.MedKeepTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MedKeepViewModel by viewModels()
    private val openPendingSheetNonce = mutableIntStateOf(0)
    private val pendingMemberIdFromIntent = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleNotificationIntent(intent)
        enableEdgeToEdge()
        UiPreferences.init(this)
        lifecycleScope.launch(Dispatchers.IO) {
            ReminderScheduler.scheduleAll(this@MainActivity)
            MedicineNotificationHelper.ensureChannels(this@MainActivity)
            TemporaryMedicineExpiryWorker.scheduleDaily(this@MainActivity)
        }
        com.medkeep.app.data.IndianMedicineDb.warmUpAsync(this)
        setContent {
            val compactTheme by UiPreferences.compactTheme.collectAsStateWithLifecycle()
            MedKeepTheme(compact = compactTheme) {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val nonce by openPendingSheetNonce
                val intentMemberId by pendingMemberIdFromIntent
                MedKeepApp(
                    state = state,
                    openPendingSheetNonce = nonce,
                    openPendingMemberId = intentMemberId,
                    onSelectMember = viewModel::selectMember,
                    onSelectCaregiver = viewModel::selectCaregiver,
                    onSaveCaregiver = viewModel::saveCaregiver,
                    onDeleteCaregiver = viewModel::deleteCaregiver,
                    onSelectTab = viewModel::selectTab,
                    onSelectRecordFilter = viewModel::selectRecordFilter,
                    onSaveMember = viewModel::saveMember,
                    onDeleteMember = viewModel::deleteMember,
                    onSaveMedicine = viewModel::saveMedicine,
                    onDeleteMedicine = viewModel::deleteMedicine,
                    onRefillMedicine = viewModel::refillMedicine,
                    onTakeDose = viewModel::takeDose,
                    onSnoozeDose = viewModel::snoozeDose,
                    onUndoDose = viewModel::undoDose,
                    onSavePrescription = viewModel::savePrescription,
                    onSavePrescriptionWithMedicines = viewModel::savePrescriptionWithMedicines,
                    onSaveScannedPrescription = viewModel::saveScannedPrescription,
                    onDeletePrescription = viewModel::deletePrescription,
                    onSaveLabReport = viewModel::saveLabReport,
                    onDeleteLabReport = viewModel::deleteLabReport,
                    onSaveVaccination = viewModel::saveVaccination,
                    onDeleteVaccination = viewModel::deleteVaccination,
                    onExportBackupJson = viewModel::exportBackupJson,
                    onRestoreBackupJson = viewModel::restoreBackupJson,
                    onToastShown = viewModel::clearToast,
                    onShowMessage = viewModel::showToast
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshData()
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(MedicineNotificationHelper.EXTRA_OPEN_PENDING_SHEET, false)) {
            val mid = intent.getLongExtra(MedicineNotificationHelper.EXTRA_MEMBER_ID_LONG, -1L)
            if (mid > 0L) {
                pendingMemberIdFromIntent.value = mid
                viewModel.selectMember(mid)
            }
            openPendingSheetNonce.intValue++
            intent.removeExtra(MedicineNotificationHelper.EXTRA_OPEN_PENDING_SHEET)
        }
    }
}
