package miningsim.block;

import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;

/** Reproducible supported blocks above a water pool and granular obstacles. */
public final class ExtractionReferenceScene {
    private ExtractionReferenceScene() { }
    public static FixedBlockSession create(int size) {
        var s=new FixedBlockSession(new World(160,97,World.Mode.BEDROCK_ENABLED),12345,size);
        var one=OreComposition.of(new OreComposition.Component(OreId.IRON,120000));
        var mixed=OreComposition.of(new OreComposition.Component(OreId.IRON,120000),
                new OreComposition.Component(OreId.COPPER,25000),
                new OreComposition.Component(OreId.SILVER,80),
                new OreComposition.Component(OreId.GOLD,5));
        Material[] rocks={Material.STONE,Material.GRANITE,Material.LIMESTONE,Material.MARBLE};
        for(int i=0;i<4;i++) {
            int x=(2+3*i)*size;
            OreComposition ore=i==0?OreComposition.EMPTY:i==1?one:mixed;
            s.blocks().place(x,96-size,false,rocks[i],ore);
            s.blocks().place(x,96-2*size,false,rocks[i],ore);
            s.blocks().place(x,96-3*size,false,rocks[i],ore);
        }
        for(int y=96-2*size;y<96;y++) for(int x=0;x<160;x++)
            if(s.world().get(x,y)==Material.AIR) s.world().set(x,y,Material.WATER);
        for(int x=0;x<160;x++) {
            int y=95;
            if(s.world().get(x,y)==Material.WATER && x>=14*size && x<18*size)
                s.world().set(x,y, x<15*size?Material.SAND:x<16*size?Material.GRAVEL:Material.SOIL);
        }
        return s;
    }
}
