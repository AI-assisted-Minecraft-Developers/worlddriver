package net.magicterra.worlddriver.testcontent;

import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.PiglinRenderer;
import net.minecraft.world.entity.Mob;

/**
 * The client half of {@link NpcContent}: how each NPC is drawn. Each loader's testmod hands {@link #renderer} to its
 * own renderer registration. Only ever loaded on a client.
 */
public final class NpcContentClient {
    private NpcContentClient() {}

    /**
     * A piglin's look for the driven piglin; nothing for the stand-ins, which are only ever measured. Vanilla's piglin
     * renderer picks its texture from the render state, not the entity type, so it draws the driven piglin unchanged.
     */
    @SuppressWarnings("unchecked")
    public static <T extends Mob> EntityRendererProvider<T> renderer(NpcContent.Npc<T> npc) {
        // Only the driven piglin, a Piglin, is drawn this way, so handing the renderer out for T is sound.
        if (npc.drawnAsPiglin()) {
            return ctx -> (EntityRenderer<T, ?>) (EntityRenderer<?, ?>) new PiglinRenderer(
                    ctx,
                    ModelLayers.PIGLIN,
                    ModelLayers.PIGLIN_BABY,
                    ModelLayers.PIGLIN_ARMOR,
                    ModelLayers.PIGLIN_BABY_ARMOR);
        }
        return NoopRenderer::new;
    }
}
