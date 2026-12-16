package com.jambonbeurre78.automation.compat.cc;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import dan200.computercraft.api.peripheral.PeripheralCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** Registered only when ComputerCraft is installed (this class is never loaded otherwise). */
public final class PlcCompat {
    private PlcCompat() {}

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlock(PeripheralCapability.get(), (level, pos, state, be, side) -> {
            SectionBlockEntity head = SectionBlockEntity.headOf(level, CabinetSectionBlock.lower(pos, state));
            return head == null ? null : new PlcPeripheral(head);
        }, Automation.SECTION.get());
        // the machining machines (single blocks and multiblock controllers): "nx_machine", see docs/API.md
        event.registerBlockEntity(PeripheralCapability.get(), com.jambonbeurre78.automation.mfg.Mfg.BE.get(), (be, side) -> new FabPeripheral(be));
        FabPeripheral.listen();
    }
}
