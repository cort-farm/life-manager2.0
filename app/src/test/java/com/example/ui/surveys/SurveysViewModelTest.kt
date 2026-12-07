package com.example.ui.surveys

import com.example.data.InMemorySurveyRepository
import com.example.model.Survey
import com.example.model.SurveyFrequency
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Opening Surveys used to close the app: the six-source combine in the view
 * model handed its values over as an array and the second and third casts were
 * swapped, so the first collection threw a ClassCastException. These tests
 * collect the state the way the screen does, so a swapped or mistyped source
 * fails here instead of on his phone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SurveysViewModelTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `collecting the state does not throw and maps every source`() = runTest {
        val repository = InMemorySurveyRepository()
        val survey = Survey(name = "Weekly review", frequency = SurveyFrequency.WEEKLY)
        repository.addSurvey(survey, emptyList())

        val viewModel = SurveysViewModel(repository)

        // Collect exactly as the screen does: the flow only starts on subscription.
        val collector = launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.surveys.size)
        assertEquals("Weekly review", state.surveys.first().name)
        // No answer yet, so the survey is due and there is no current survey open.
        assertEquals(setOf(survey.id), state.dueSurveyIds)
        assertNull(state.currentSurvey)
        assertEquals(emptyList<Any>(), state.currentResponses)
        assertEquals(false, state.isCreatingSurvey)
        assertNull(state.selectedResponseForEdit)

        collector.cancel()
    }

    @Test
    fun `opening a survey fills the current survey and its responses`() = runTest {
        val repository = InMemorySurveyRepository()
        val survey = Survey(name = "Daily check", frequency = SurveyFrequency.DAILY)
        repository.addSurvey(survey, emptyList())
        repository.saveNewResponse(survey.id, emptyMap())

        val viewModel = SurveysViewModel(repository)
        val collector = launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        viewModel.openSurvey(survey.id)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(survey.id, state.currentSurvey?.id)
        assertEquals(1, state.currentResponses.size)
        // Answered today, so a daily survey is not due again yet.
        assertTrue(state.dueSurveyIds.isEmpty())

        collector.cancel()
    }

    @Test
    fun `creating a survey flips the creation flag`() = runTest {
        val viewModel = SurveysViewModel(InMemorySurveyRepository())
        val collector = launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        viewModel.startCreateSurvey()
        advanceUntilIdle()
        assertEquals(true, viewModel.uiState.value.isCreatingSurvey)

        viewModel.cancelCreateSurvey()
        advanceUntilIdle()
        assertEquals(false, viewModel.uiState.value.isCreatingSurvey)

        collector.cancel()
    }
}
