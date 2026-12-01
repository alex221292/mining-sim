package miningsim.block;

import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;

/** Granular lanes, including an open shaft and a multi-block pile. */
public final class GranularReferenceScene {
    private GranularReferenceScene() { }
    public static FixedBlockSession create(int size) {
        var s=new FixedBlockSession(new World(56*size,8*size+1,World.Mode.BEDROCK_ENABLED),12345,size);
        var w=s.world(); int y=3*size;
        var one=OreComposition.of(new OreComposition.Component(OreId.IRON,120000));
        var four=OreComposition.of(new OreComposition.Component(OreId.IRON,120000),new OreComposition.Component(OreId.COPPER,25000),new OreComposition.Component(OreId.SILVER,80),new OreComposition.Component(OreId.GOLD,5));
        for(int lane=0;lane<11;lane++) {
            int x=(3*lane+1)*size;
            s.blocks().place(x,y-size,false,Material.GRANITE);
            if(lane<9) {
                for(int xx=x-size;xx<x+2*size;xx++) w.set(xx,y+size,Material.WOOD);
                for(int yy=y;yy<y+size;yy++) { w.set(x-size,yy,Material.WOOD); w.set(x+2*size-1,yy,Material.WOOD); }
            }
            switch(lane) {
                case 0 -> w.set(x,y+size-1,Material.SAND);
                case 1 -> { for(int dx=0;dx<size;dx++) w.set(x+dx,y+size-1,Material.SAND); }
                case 2 -> { for(int dy=0;dy<2;dy++) for(int dx=0;dx<size;dx++) w.set(x+dx,y+size-1-dy,Material.STONE_GRIT); }
                case 3 -> { for(int dy=0;dy<3;dy++) for(int dx=0;dx<size;dx++) { w.set(x+dx,y+size-1-dy,Material.GRANITE_GRIT); w.setGritOre(x+dx,y+size-1-dy,(dx+dy)%2==0?one:four); } }
                case 4 -> { for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) w.set(x+dx,y+dy,Material.GRAVEL); }
                case 5 -> {
                    s.blocks().place(x,y-2*size,false,Material.MARBLE,one);
                    for(int dy=0;dy<size;dy++) { w.set(x-1,y+dy,Material.WOOD); w.set(x+size,y+dy,Material.WOOD); for(int dx=0;dx<size;dx++) w.set(x+dx,y+dy,Material.STONE_GRIT); }
                }
                case 6 -> { for(int yy=y;yy<y+size;yy++) { w.set(x-1,yy,Material.WOOD); w.set(x+size,yy,Material.WOOD); } w.set(x,y+size-1,Material.SOIL); }
                case 7 -> { for(int dy=size/2;dy<size;dy++) for(int dx=0;dx<size;dx++) w.set(x+dx,y+dy,Material.WATER); }
                case 8 -> { w.set(x,y+size-1,Material.STONE_GRIT); w.setGritOre(x,y+size-1,four); w.set(x+1,y+size-1,Material.WATER); }
                case 9 -> {
                    for(int yy=y-size;yy<8*size;yy+=size) {
                        s.blocks().place(x-size,yy,false,Material.STONE);
                        s.blocks().place(x+size,yy,false,Material.STONE);
                    }
                    for(int dx=0;dx<size;dx++) {
                        w.set(x+dx,8*size-1,Material.SAND);
                        w.set(x+dx,8*size-2,Material.STONE_GRIT);
                        w.setGritOre(x+dx,8*size-2,dx%2==0?one:four);
                    }
                }
                case 10 -> {
                    s.blocks().place(x+size,y-size,false,Material.GRANITE);
                    s.blocks().place(x,y-2*size,false,Material.MARBLE,one);
                    s.blocks().place(x+size,y-2*size,false,Material.MARBLE,four);
                    for(int xx=x-1;xx<=x+2*size;xx++) w.set(xx,y+size,Material.WOOD);
                    for(int yy=y;yy<y+size;yy++) {
                        w.set(x-1,yy,Material.WOOD); w.set(x+2*size,yy,Material.WOOD);
                        for(int xx=x;xx<x+2*size;xx++) w.set(xx,yy,Material.SAND);
                    }
                }
                default -> throw new AssertionError();
            }
        }
        // A broad dense spoil field exercises radius-limited falling blocks and their upper neighbours.
        for(int yy=4*size;yy<8*size;yy++) for(int xx=36*size;xx<56*size;xx++) w.set(xx,yy,Material.SAND);
        for(int column=0;column<3;column++) {
            s.blocks().place((40+column)*size,2*size,false,Material.GRANITE);
            s.blocks().place((40+column)*size,size,false,Material.MARBLE,one);
        }
        // Start in flight so the first physical step exercises the initial fixtures before cellular settling.
        var saved=s.blocks().saveState();
        var flying=saved.blocks().stream().map(b->new FixedBlockWorld.SavedBlock(b.id(),b.x(),b.y(),FixedBlockWorld.State.FALLING,0,false,b.material(),b.ores())).toList();
        var result=new FixedBlockSession(w,12345,size);
        result.blocks().restoreState(new FixedBlockWorld.SavedState(saved.nextId(),flying));
        return result;
    }
}
