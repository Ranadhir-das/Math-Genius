package com.mathgenius.app.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.mathgenius.app.domain.model.AppLanguage
import com.mathgenius.app.domain.model.ThemePreference
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DataStorePreferencesRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun defaultsAndUpdatesPersistAcrossReads() = runTest {
        val dataStoreScope = TestScope(UnconfinedTestDispatcher(testScheduler))
        val dataStore = PreferenceDataStoreFactory.create(
            scope = dataStoreScope,
            produceFile = { File(tempFolder.newFolder(), "test_math_genius.preferences_pb") }
        )
        val repository = DataStorePreferencesRepository(dataStore)

        val defaults = repository.userPreferences.first()
        assertEquals(ThemePreference.SYSTEM, defaults.themePreference)
        assertEquals(AppLanguage.ENGLISH, defaults.language)
        assertTrue(defaults.hapticFeedbackEnabled)
        assertFalse(defaults.compactKeypadLayout)
        assertTrue(defaults.showCategoryDescriptions)

        repository.setThemePreference(ThemePreference.DARK)
        repository.setHapticFeedbackEnabled(false)
        repository.setCompactKeypadLayout(true)
        repository.setShowCategoryDescriptions(false)

        val updated = repository.userPreferences.first()
        assertEquals(ThemePreference.DARK, updated.themePreference)
        assertFalse(updated.hapticFeedbackEnabled)
        assertTrue(updated.compactKeypadLayout)
        assertFalse(updated.showCategoryDescriptions)

        repository.setThemePreference(ThemePreference.LIGHT)
        assertEquals(ThemePreference.LIGHT, repository.userPreferences.first().themePreference)
    }
}
