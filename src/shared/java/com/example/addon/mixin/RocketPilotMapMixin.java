package com.example.addon.mixin;

import com.example.addon.modules.movement.RocketPilot;
import com.example.addon.modules.movement.RocketPilot.FlightPattern;
import com.example.addon.utils.movement.XaeroScoutMap;
import java.util.ArrayList;
import meteordevelopment.meteorclient.systems.modules.Modules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.map.gui.GuiMap;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

@Pseudo
@Mixin(value = GuiMap.class, remap = false)
public abstract class RocketPilotMapMixin {
    @Shadow(remap = false) private int rightClickX;
    @Shadow(remap = false) private int rightClickZ;

    @Inject(method = "getRightClickOptions", at = @At("RETURN"), remap = false)
    private void tim$flightOptions(CallbackInfoReturnable<ArrayList<RightClickOption>> cir) {
        var modules = Modules.get();
        RocketPilot pilot = modules == null ? null : modules.get(RocketPilot.class);
        if (pilot == null || !pilot.canStartMapFlight()) return;
        var options = cir.getReturnValue();
        var map = (IRightClickableElement) (Object) this;
        XaeroScoutMap.addTargetOption(options, map, pilot, rightClickX, rightClickZ, "Rocket Pilot: Manual", FlightPattern.Manual);
        XaeroScoutMap.addTargetOption(options, map, pilot, rightClickX, rightClickZ, "Rocket Pilot: Drunk", FlightPattern.Drunk);
        XaeroScoutMap.addTargetOption(options, map, pilot, rightClickX, rightClickZ,
            pilot.lastGridWasCircle.get() ? "Rocket Pilot: Circle" : "Rocket Pilot: Grid", FlightPattern.Grid);
        XaeroScoutMap.addTargetOption(options, map, pilot, rightClickX, rightClickZ, "Rocket Pilot: Area Scout", FlightPattern.AreaScout);
    }
}
