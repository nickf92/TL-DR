package it.tldl.app.ui

import android.app.Application
import android.content.Context
import androidx.work.testing.WorkManagerTestInitHelper
import it.tldl.app.core.database.HistoryRepository
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SettingsViewModelHistoryTest {

    @Test
    fun `fresh install exposes persistent history as disabled`() {
        val application = RuntimeEnvironment.getApplication() as Application
        application.getSharedPreferences("tldl_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        WorkManagerTestInitHelper.initializeTestWorkManager(application)

        val viewModel = SettingsViewModel(application)

        assertFalse(viewModel.isHistoryOptInEnabled.value)
    }

    @Test
    fun `history opt in toggle stays consistent with repository`() {
        val application = RuntimeEnvironment.getApplication() as Application
        application.getSharedPreferences("tldl_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        WorkManagerTestInitHelper.initializeTestWorkManager(application)
        val viewModel = SettingsViewModel(application)
        val repository = HistoryRepository(context = application, dao = null)

        viewModel.toggleHistoryOptIn(true)

        assertTrue(viewModel.isHistoryOptInEnabled.value)
        assertTrue(repository.isOptInEnabled)

        viewModel.toggleHistoryOptIn(false)

        assertFalse(viewModel.isHistoryOptInEnabled.value)
        assertFalse(repository.isOptInEnabled)
    }
}
