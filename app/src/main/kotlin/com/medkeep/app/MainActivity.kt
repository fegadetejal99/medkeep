package com.medkeep.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.medkeep.app.notifications.MedicineNotificationHelper
import com.medkeep.app.notifications.ReminderScheduler
import com.medkeep.app.workers.TemporaryMedicineExpiryWorker
import com.medkeep.app.ui.MedKeepApp
import com.medkeep.app.ui.main.MedKeepViewModel
import com.medkeep.app.ui.theme.MedKeepTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MedKeepViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReminderScheduler.scheduleAll(this)
        MedicineNotificationHelper.ensureChannels(this)
        TemporaryMedicineExpiryWorker.scheduleDaily(this)
        enableEdgeToEdge()
        setContent {
            MedKeepTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                MedKeepApp(
                    state = state,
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
                    onUndoDose = viewModel::undoDose,
                    onSavePrescription = viewModel::savePrescription,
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
}
