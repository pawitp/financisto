package ru.orangesoftware.financisto.jobs;

import androidx.annotation.NonNull;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class JobsTest {

    /** Jobs wait here until the test runs them. */
    private final ArrayDeque<Runnable> queue = new ArrayDeque<>();
    private Jobs jobs;
    private Screen screen;

    @Before
    public void setUp() {
        Jobs.setExecutor(queue::add);
        jobs = new Jobs();
        jobs.attach(ApplicationProvider.getApplicationContext());
        screen = new Screen();
        screen.lifecycle.setCurrentState(Lifecycle.State.RESUMED);
    }

    @After
    public void tearDown() {
        Jobs.setExecutor(null);
    }

    private void runJobs() {
        while (!queue.isEmpty()) {
            queue.poll().run();
        }
        ShadowLooper.idleMainLooper();
    }

    @Test
    public void a_job_reports_that_it_runs_then_its_result_once() {
        Events events = new Events();
        jobs.observe("k", screen, events);
        jobs.start("k", job -> "done");
        assertEquals(List.of("running"), events.log);
        assertTrue(jobs.isRunning("k"));

        runJobs();

        assertEquals(List.of("running", "success:done", "finished"), events.log);
        assertFalse(jobs.isRunning("k"));
    }

    @Test
    public void a_result_waits_for_the_screen_to_be_started() {
        Events events = new Events();
        jobs.observe("k", screen, events);
        jobs.start("k", job -> 42);
        screen.lifecycle.setCurrentState(Lifecycle.State.CREATED);

        runJobs();
        assertEquals(List.of("running"), events.log);

        screen.lifecycle.setCurrentState(Lifecycle.State.RESUMED);
        assertEquals(List.of("running", "success:42", "finished"), events.log);
    }

    @Test
    public void a_recreated_screen_gets_a_job_still_running_and_then_its_result() {
        Events first = new Events();
        jobs.observe("k", screen, first);
        jobs.start("k", job -> "rate");
        screen.lifecycle.setCurrentState(Lifecycle.State.DESTROYED);

        Screen recreated = new Screen();
        recreated.lifecycle.setCurrentState(Lifecycle.State.RESUMED);
        Events second = new Events();
        jobs.observe("k", recreated, second);
        assertEquals("the new screen shows that it is busy", List.of("running"), second.log);

        runJobs();

        assertEquals(List.of("running"), first.log);
        assertEquals(List.of("running", "success:rate", "finished"), second.log);
    }

    @Test
    public void a_result_already_delivered_is_not_shown_again_after_recreation() {
        jobs.observe("k", screen, new Events());
        jobs.start("k", job -> "saved");
        runJobs();
        screen.lifecycle.setCurrentState(Lifecycle.State.DESTROYED);

        Screen recreated = new Screen();
        recreated.lifecycle.setCurrentState(Lifecycle.State.RESUMED);
        Events second = new Events();
        jobs.observe("k", recreated, second);

        assertEquals(List.of(), second.log);
    }

    @Test
    public void a_job_replaced_under_its_key_is_not_reported() {
        Events events = new Events();
        jobs.observe("k", screen, events);
        jobs.start("k", job -> "old");
        jobs.start("k", job -> "new");

        runJobs();

        assertEquals(List.of("running", "running", "success:new", "finished"), events.log);
    }

    @Test
    public void a_replaced_job_that_has_not_started_does_not_run() {
        AtomicBoolean ran = new AtomicBoolean();
        jobs.start("k", job -> {
            ran.set(true);
            return null;
        });
        jobs.start("k", job -> null);
        runJobs();
        assertFalse(ran.get());
    }

    @Test
    public void cancelling_reports_it_and_drops_the_result() {
        Events events = new Events();
        jobs.observe("k", screen, events);
        boolean[] cancelledInside = {false};
        jobs.start("k", job -> {
            cancelledInside[0] = job.isCancelled();
            return "late";
        });
        Runnable job = queue.poll();
        jobs.cancel("k");
        job.run();
        ShadowLooper.idleMainLooper();

        assertEquals(List.of("running", "cancelled", "finished"), events.log);
        assertFalse(jobs.isRunning("k"));
        assertFalse("a job cancelled before it starts does not run", cancelledInside[0]);
    }

    @Test
    public void a_failure_is_reported() {
        Events events = new Events();
        jobs.observe("k", screen, events);
        jobs.start("k", job -> {
            throw new IllegalStateException("broken");
        });
        runJobs();
        assertEquals(List.of("running", "failure:broken", "finished"), events.log);
    }

    @Test
    public void progress_arrives_in_order_before_the_result() {
        Events events = new Events();
        jobs.observe("k", screen, events);
        jobs.start("k", job -> {
            job.progress("a");
            job.progress("b");
            return "c";
        });
        runJobs();
        assertEquals(List.of("running", "progress:a", "progress:b", "success:c", "finished"), events.log);
    }

    @Test
    public void a_listener_added_after_the_end_gets_it_once() {
        jobs.start("k", job -> {
            job.progress("uploading");
            return null;
        });
        runJobs();

        Events late = new Events();
        jobs.observe("k", screen, late);
        Events later = new Events();
        jobs.observe("k", screen, later);

        assertEquals(List.of("success:null", "finished"), late.log);
        assertEquals(List.of(), later.log);
    }

    @Test
    public void stopping_a_listener_leaves_the_result_for_the_next_one() {
        Events first = new Events();
        Runnable stop = jobs.observe("k", screen, first);
        jobs.start("k", job -> "files");
        stop.run();
        Events second = new Events();
        jobs.observe("k", screen, second);
        runJobs();
        assertEquals(List.of("running"), first.log);
        assertEquals(List.of("running", "success:files", "finished"), second.log);
    }

    @Test
    public void jobs_run_to_the_end_unheard_when_their_screen_is_finished() {
        Events events = new Events();
        jobs.observe("k", screen, events);
        List<String> done = new ArrayList<>();
        jobs.start("k", job -> {
            done.add(job.isCancelled() ? "cancelled" : "ran");
            return "unheard";
        });
        jobs.onCleared();
        runJobs();
        assertEquals(List.of("ran"), done);
        assertEquals(List.of("running"), events.log);
        assertFalse(jobs.isRunning("k"));
    }

    @Test
    public void each_key_runs_on_its_own() {
        Events a = new Events();
        Events b = new Events();
        jobs.observe("a", screen, a);
        jobs.observe("b", screen, b);
        jobs.start("a", job -> 1);
        jobs.start("b", job -> 2);
        runJobs();
        assertEquals(List.of("running", "success:1", "finished"), a.log);
        assertEquals(List.of("running", "success:2", "finished"), b.log);
    }

    @Test
    public void the_pool_runs_jobs_side_by_side() throws Exception {
        Jobs.setExecutor(null);
        CountDownLatch bothStarted = new CountDownLatch(2);
        Job<Boolean> waitForTheOther = job -> {
            bothStarted.countDown();
            return bothStarted.await(5, TimeUnit.SECONDS);
        };
        Events a = new Events();
        Events b = new Events();
        jobs.observe("a", screen, a);
        jobs.observe("b", screen, b);
        jobs.start("a", waitForTheOther);
        jobs.start("b", waitForTheOther);
        for (int i = 0; i < 500 && (a.log.size() < 3 || b.log.size() < 3); i++) {
            Thread.sleep(10);
            ShadowLooper.idleMainLooper();
        }
        assertEquals(List.of("running", "success:true", "finished"), a.log);
        assertEquals(List.of("running", "success:true", "finished"), b.log);
    }

    @Test
    public void a_job_gets_its_own_database_connection() {
        Events events = new Events();
        jobs.observe("k", screen, events);
        jobs.start("k", job -> job.db().getAllCurrenciesList().size() >= 0
                && job.context() == ApplicationProvider.getApplicationContext());
        runJobs();
        assertEquals(List.of("running", "success:true", "finished"), events.log);
    }

    private static class Screen implements LifecycleOwner {
        final LifecycleRegistry lifecycle = new LifecycleRegistry(this);

        @NonNull
        @Override
        public Lifecycle getLifecycle() {
            return lifecycle;
        }
    }

    private static class Events implements JobListener<Object> {
        final List<String> log = new ArrayList<>();

        @Override
        public void onRunning() {
            log.add("running");
        }

        @Override
        public void onProgress(Object value) {
            log.add("progress:" + value);
        }

        @Override
        public void onSuccess(Object result) {
            log.add("success:" + result);
        }

        @Override
        public void onFailure(Throwable error) {
            log.add("failure:" + error.getMessage());
        }

        @Override
        public void onCancelled() {
            log.add("cancelled");
        }

        @Override
        public void onFinished() {
            log.add("finished");
        }
    }
}
