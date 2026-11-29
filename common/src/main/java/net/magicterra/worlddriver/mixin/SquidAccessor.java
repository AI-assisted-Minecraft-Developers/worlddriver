package net.magicterra.worlddriver.mixin;

import net.minecraft.world.entity.animal.squid.Squid;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * A squid's swim vector, for a driven squid ({@code game/body/MobBody}): its own random-swim goal writes it, and the
 * squid's {@code aiStep} turns it into motion every tick, so a driver has to clear it to be the only thing moving it.
 */
@Mixin(Squid.class)
public interface SquidAccessor {

    /** Set the swim vector the squid's {@code aiStep} moves it by. */
    @Accessor("movementVector")
    void worlddriver$setMovementVector(Vec3 movement);
}
