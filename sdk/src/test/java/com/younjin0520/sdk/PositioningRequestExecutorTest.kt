package com.younjin0520.sdk

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class PositioningRequestExecutorTest {

    @Test
    fun execute_returnsSuccess_whenLocationIsAvailable() = runTest {

        // Given
        val executor = createExecutor()

        val expected = PositioningResult.Success(
            latitude = 37.0,
            longitude = 127.0,
            accuracyMeters = 10f,
            timestampMillis = 1_000L,
            requestDurationMillis = 1_000L,
            locationAgeMillis = 0L
        )

        // When
        val actual = executor.execute {
            delay(1_000L)
            expected
        }

        // Then
        assertEquals(expected, actual)
    }

    @Test
    fun execute_returnsTimeout_whenRequestExceedsTimeLimit() = runTest {

        // Given
        val executor = createExecutor()

        // When
        val actual = executor.execute {
            delay(15_000L)

            PositioningResult.Success(
                latitude = 37.0,
                longitude = 127.0,
                accuracyMeters = 10f,
                timestampMillis = 15_000L,
                requestDurationMillis = 15_000L,
                locationAgeMillis = 0L
            )
        }

        // Then
        val expected = PositioningResult.Failure(
            error = PositioningError.TIMEOUT,
            requestDurationMillis = 10_000L
        )

        assertEquals(expected, actual)
        assertEquals(10_000L, testScheduler.currentTime)
    }

    @Test
    fun execute_rejectsDuplicateRequest_whenAlreadyInProgress() = runTest {

        // Given
        val executor = createExecutor()

        val expected = PositioningResult.Success(
            latitude = 37.0,
            longitude = 127.0,
            accuracyMeters = 10f,
            timestampMillis = 5_000L,
            requestDurationMillis = 5_000L,
            locationAgeMillis = 0L
        )

        var secondRequestExecuted = false

        // When
        val firstRequest = async {
            executor.execute {
                delay(5_000L)
                expected
            }
        }

        // 첫 번째 요청이 실행되어 대기 상태에 들어가도록 처리
        runCurrent()

        val secondResult = executor.execute {
            secondRequestExecuted = true
            expected
        }

        // Then
        assertEquals(
            PositioningResult.Failure(
                error = PositioningError.ALREADY_IN_PROGRESS,
                requestDurationMillis = 0L
            ),
            secondResult
        )

        assertFalse(secondRequestExecuted)

        assertEquals(0L, testScheduler.currentTime)

        assertEquals(expected, firstRequest.await())

        assertEquals(5_000L, testScheduler.currentTime)
    }

    private fun TestScope.createExecutor(): PositioningRequestExecutor {
        return PositioningRequestExecutor(
            nowNanos = {
                TimeUnit.MILLISECONDS.toNanos(
                    testScheduler.currentTime
                )
            }
        )
    }
}