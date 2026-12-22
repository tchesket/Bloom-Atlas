package com.example.ui.components

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger

/**
 * Reusable daemon worker pool for deterministic, non-destructive parallel geometry generation and
 * per-frame mesh deformation (startup SDF projection, vulva patch/arch updates, head/hair rig).
 *
 * Design invariants:
 * - Calling thread participates in the final chunk so there is zero wasted core and zero deadlock
 *   even if nested calls occur (nested calls fall back cleanly to sequential execution via
 *   [inWorkerThread]).
 * - Every parallelized loop operates on disjoint index ranges into pre-allocated arrays, so outputs
 *   are bit-identical to sequential execution.
 * - Daemon threads require no explicit teardown and never block process exit.
 */
internal object BlossomParallelWorkers {

    private val threadIdGen = AtomicInteger(1)
    private val inWorkerThread = ThreadLocal<Boolean>()

    /** Number of total concurrent lanes (calling thread + worker threads), capped at 8. */
    val parallelism: Int = Runtime.getRuntime().availableProcessors().coerceIn(2, 8)

    private val workerCount: Int = (parallelism - 1).coerceAtLeast(1)

    private val executor = Executors.newFixedThreadPool(workerCount) { runnable ->
        Thread({
            inWorkerThread.set(true)
            try {
                runnable.run()
            } finally {
                inWorkerThread.remove()
            }
        }, "BlossomGeoWorker-${threadIdGen.getAndIncrement()}").apply {
            isDaemon = true
        }
    }

    /** Primitive-specialized functional interface avoiding Int boxing and 4x inline bytecode bloat. */
    fun interface RangeWorker {
        fun run(workerIndex: Int, start: Int, end: Int)
    }

    /**
     * Splits `[0, count)` into disjoint contiguous chunks `[start, end)` and executes [body]
     * across the worker pool + calling thread, waiting for all chunks to finish before returning.
     *
     * Falls back to inline single-threaded execution when [count] is small or when already inside
     * a worker thread (preventing nested thread-pool starvation).
     */
    fun parallelFor(
        count: Int,
        minChunk: Int = 256,
        body: RangeWorker
    ) {
        if (count <= 0) return
        if (count < minChunk * 2 || parallelism <= 1 || inWorkerThread.get() == true) {
            body.run(0, 0, count)
            return
        }
        val chunks = minOf(parallelism, (count + minChunk - 1) / minChunk)
        if (chunks <= 1) {
            body.run(0, 0, count)
            return
        }
        val chunkSize = (count + chunks - 1) / chunks
        val futures = arrayOfNulls<Future<*>>(chunks - 1)
        var submitted = 0
        for (c in 0 until chunks - 1) {
            val s = c * chunkSize
            val e = minOf(count, s + chunkSize)
            if (s >= e) break
            val workerIdx = c + 1
            futures[submitted++] = executor.submit {
                body.run(workerIdx, s, e)
            }
        }
        val lastStart = (chunks - 1) * chunkSize
        var firstError: Throwable? = null
        if (lastStart < count) {
            try {
                body.run(0, lastStart, count)
            } catch (t: Throwable) {
                firstError = t
            }
        }
        for (i in 0 until submitted) {
            try {
                futures[i]?.get()
            } catch (t: Throwable) {
                if (firstError == null) firstError = t.cause ?: t
            }
        }
        if (firstError != null) throw firstError
    }

    /**
     * Runs two independent tasks concurrently (task B on a worker thread, task A on calling thread)
     * and returns both results once both complete. Falls back to sequential if already on a worker.
     */
    fun <A, B> runPair(taskA: () -> A, taskB: () -> B): Pair<A, B> {
        if (parallelism <= 1 || inWorkerThread.get() == true) {
            return taskA() to taskB()
        }
        val futureB: Future<B> = executor.submit(Callable { taskB() })
        var errA: Throwable? = null
        var resA: A? = null
        try {
            resA = taskA()
        } catch (t: Throwable) {
            errA = t
        }
        val resB: B = try {
            futureB.get()
        } catch (t: Throwable) {
            if (errA != null) throw errA
            throw t.cause ?: t
        }
        if (errA != null) throw errA
        @Suppress("UNCHECKED_CAST")
        return (resA as A) to resB
    }

    /**
     * Submits a task for asynchronous execution on the worker pool. If called from inside a worker,
     * executes inline immediately to guarantee zero thread-pool starvation.
     */
    fun <T> submit(task: () -> T): Future<T> {
        if (parallelism <= 1 || inWorkerThread.get() == true) {
            val result = try {
                Result.success(task())
            } catch (t: Throwable) {
                Result.failure(t)
            }
            return object : Future<T> {
                override fun cancel(mayInterruptIfRunning: Boolean) = false
                override fun isCancelled() = false
                override fun isDone() = true
                override fun get(): T = result.getOrThrow()
                override fun get(timeout: Long, unit: java.util.concurrent.TimeUnit): T = result.getOrThrow()
            }
        }
        return executor.submit(Callable { task() })
    }
}
// AI Studio sync refresh 2026-12-22
