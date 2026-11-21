package com.gtnhadjust.machine.proxy;

import java.lang.reflect.Field;

import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;

final class ProxyDiracTide {

    private static final String CONTROLLER = "com.newmaa.othtech.machine.OTEMegaQFT";

    private ProxyDiracTide() {}

    /** Read the tier recorded by the source's own StructureLib scan without re-forming the source. */
    static int outputMultiplier(MTEMultiBlockBase source) {
        if (!CONTROLLER.equals(
            source.getClass()
                .getName()))
            return 1;
        try {
            int tier = StructureField.TIER.getInt(source);
            return tier >= 9 ? 3 : tier >= 6 ? 2 : 1;
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read Dirac Tide stabilisation field tier", failure);
        }
    }

    private static final class StructureField {

        private static final Field TIER = resolve();

        private static Field resolve() {
            try {
                Field tier = Class.forName(CONTROLLER)
                    .getDeclaredField("stabilisationFieldMetadata");
                tier.setAccessible(true);
                return tier;
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Cannot locate Dirac Tide stabilisation field tier", failure);
            }
        }
    }
}
