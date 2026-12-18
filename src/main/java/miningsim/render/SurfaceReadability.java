package miningsim.render;

import miningsim.world.Material;

/** Visual-only surface depth and attenuation, shared by sky and local lights. */
final class SurfaceReadability {
    private SurfaceReadability() { }

    static int depth(Material material, int blockSize) {
        if (material.isFixedRock()) return blockSize;
        return material.category()==Material.Category.GRANULAR ? 4 : 1;
    }
    static boolean sameForm(Material first, Material next) {
        if (first.isFixedRock()) return next.isFixedRock();
        return first.category()==Material.Category.GRANULAR && next.category()==Material.Category.GRANULAR;
    }
    static int intensity(int offset, int depth) {
        return depth==1 ? 255 : 255*(2*(depth-1)-offset)/(2*(depth-1));
    }
}
