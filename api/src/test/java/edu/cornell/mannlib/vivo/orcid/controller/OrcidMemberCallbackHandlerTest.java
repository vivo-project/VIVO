package edu.cornell.mannlib.vivo.orcid.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.Test;

public class OrcidMemberCallbackHandlerTest {

    private static final long NOW = 1_800_000_000_000L;

    private static final long RETENTION_MILLIS = 10 * 60 * 1000L;

    @Test
    public void codeIsAcceptedOnlyOnce() {
        String code = uniqueCode();

        assertTrue(OrcidMemberCallbackHandler.markCodeAsUsed(code, NOW));
        assertFalse(OrcidMemberCallbackHandler.markCodeAsUsed(code, NOW + 1_000));
        assertFalse(OrcidMemberCallbackHandler.markCodeAsUsed(code, NOW + RETENTION_MILLIS));
    }

    @Test
    public void differentCodesDoNotBlockEachOther() {
        assertTrue(OrcidMemberCallbackHandler.markCodeAsUsed(uniqueCode(), NOW));
        assertTrue(OrcidMemberCallbackHandler.markCodeAsUsed(uniqueCode(), NOW));
    }

    @Test
    public void usedCodesAreForgottenAfterRetention() {
        String code = uniqueCode();

        assertTrue(OrcidMemberCallbackHandler.markCodeAsUsed(code, NOW));
        assertTrue(OrcidMemberCallbackHandler.markCodeAsUsed(code, NOW + RETENTION_MILLIS + 1));
    }

    @Test
    public void onlyOneOfConcurrentCallbacksWithSameCodeProceeds() throws Exception {
        String code = uniqueCode();
        int threads = 16;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);

        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Callable<Boolean> attempt = () -> {
                    start.await();
                    return OrcidMemberCallbackHandler.markCodeAsUsed(code, NOW);
                };
                results.add(pool.submit(attempt));
            }
            start.countDown();

            int accepted = 0;
            for (Future<Boolean> result : results) {
                if (result.get()) {
                    accepted++;
                }
            }
            assertEquals(1, accepted);
        } finally {
            pool.shutdownNow();
        }
    }

    private static String uniqueCode() {
        return UUID.randomUUID().toString();
    }
}
