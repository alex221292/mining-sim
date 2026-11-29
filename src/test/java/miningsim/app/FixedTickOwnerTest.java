package miningsim.app;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.atomic.AtomicReference;
import miningsim.block.FixedBlockSession;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class FixedTickOwnerTest {
    @Test void dedicatedSerialOwnerAndVisibleCompletion() {
        try(var owner=new FixedTickOwner()) {
            var caller=Thread.currentThread();
            var actual=new AtomicReference<Thread>();
            var session=new FixedBlockSession(new World(16,17,World.Mode.BEDROCK_ENABLED),1,4);
            session.enqueue(()-> {
                actual.set(Thread.currentThread());
                assertTrue(session.blocks().place(0,12,false,Material.LIMESTONE));
                session.mining().select(true,0,12);
            });
            var control=new SimulationControl(()->owner.tick(session::tick));
            for(int i=0;i<29;i++) assertTrue(control.tick());
            assertNotSame(caller,actual.get());
            control.togglePause(); assertFalse(control.tick());
            assertTrue(control.singleStep());
            assertNull(session.blocks().blockAt(0,12));
            var second=new AtomicReference<Thread>();
            owner.tick(()->second.set(Thread.currentThread()));
            assertSame(actual.get(),second.get());
        }
    }
    @Test void propagatesTickFailure() {
        try(var owner=new FixedTickOwner()) {
            assertThrows(IllegalStateException.class,()->owner.tick(()->{throw new IllegalStateException("test");}));
        }
    }
}
