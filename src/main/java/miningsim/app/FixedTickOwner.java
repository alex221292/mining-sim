package miningsim.app;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;

/** Dedicated fixed-world tick owner; the caller waits before reading or editing the world. */
public final class FixedTickOwner implements AutoCloseable {
    private final java.util.concurrent.ExecutorService executor=Executors.newSingleThreadExecutor(r -> {
        var thread=new Thread(r,"fixed-world-owner");
        thread.setDaemon(true);
        return thread;
    });
    public void tick(Runnable tick) {
        var result=executor.submit(tick);
        boolean interrupted=false;
        try {
            for(;;) try { result.get(); return; }
            catch(InterruptedException e) { interrupted=true; }
            catch(ExecutionException e) {
                var cause=e.getCause();
                if(cause instanceof RuntimeException failure) throw failure;
                if(cause instanceof Error failure) throw failure;
                throw new IllegalStateException(cause);
            }
        } finally { if(interrupted) Thread.currentThread().interrupt(); }
    }
    @Override public void close() { executor.shutdown(); }
}
