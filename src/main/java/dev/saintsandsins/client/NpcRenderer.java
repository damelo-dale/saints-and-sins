package dev.saintsandsins.client;

import dev.saintsandsins.Faction;
import dev.saintsandsins.npc.CorinthioNpcEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

/** Draws NPCs with the player model and a skin, with name, faction title and a quest marker overhead. */
public final class NpcRenderer extends MobEntityRenderer<CorinthioNpcEntity, PlayerEntityModel<CorinthioNpcEntity>> {
    public NpcRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false), 0.5f);
        addFeature(new net.minecraft.client.render.entity.feature.ArmorFeatureRenderer<>(this,
                new net.minecraft.client.render.entity.model.BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_INNER_ARMOR)),
                new net.minecraft.client.render.entity.model.BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_OUTER_ARMOR)), ctx.getModelManager()));
        addFeature(new net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer<>(this, ctx.getHeldItemRenderer()));
    }

    @Override
    public Identifier getTexture(CorinthioNpcEntity e) {
        String s = e.skin();
        if (s.startsWith("player:") || s.startsWith("looks:")) {
            Identifier id = Skins.forSpec(s);
            return id != null ? id : Identifier.ofVanilla("textures/entity/player/wide/steve.png");
        }
        return s.contains(":") ? Identifier.of(s) : Identifier.ofVanilla("textures/entity/player/wide/" + s + ".png");
    }

    @Override
    protected boolean hasLabel(CorinthioNpcEntity e) { return false; }

    /** A crawling actor (pose SWIMMING) lies prone, as a crawling player does. */
    @Override
    protected void setupTransforms(CorinthioNpcEntity e, MatrixStack m, float animationProgress, float bodyYaw, float tickDelta, float scale) {
        super.setupTransforms(e, m, animationProgress, bodyYaw, tickDelta, scale);
        float lean = e.getLeaningPitch(tickDelta);
        if (lean > 0) {
            m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(net.minecraft.util.math.MathHelper.lerp(lean, 0f, -90f)));
            if (e.isInSwimmingPose()) m.translate(0f, -1f, 0.3f);
        }
    }

    @Override
    public void render(CorinthioNpcEntity e, float yaw, float tickDelta, MatrixStack m, VertexConsumerProvider v, int light) {
        model.sneaking = e.isInSneakingPose();
        model.rightArmPose = armPose(e, net.minecraft.util.Hand.MAIN_HAND);
        model.leftArmPose = armPose(e, net.minecraft.util.Hand.OFF_HAND);
        if (e.isInvisible()) return;   // indoors for the night
        super.render(e, yaw, tickDelta, m, v, light);
        if (e.isActor() || dispatcher.getSquaredDistanceToCamera(e) > 40 * 40) return;
        Faction f = Faction.byId(e.factionId());
        float y = e.getHeight() + 0.3f;
        if (!e.npcTitle().isEmpty()) { label(m, v, light, Text.literal("<" + e.npcTitle() + ">"), y, 0xFFCFCFCF, 0.8f); y += 0.25f; }
        label(m, v, light, Text.literal(e.npcName()), y, f != null ? f.color : 0xFFFFE680, 1f);
        y += 0.35f;
        switch (ClientState.marker(e.npcId())) {
            case "!" -> label(m, v, 0xF000F0, Text.literal("!"), y, 0xFFFFD200, 3f);
            case "?" -> label(m, v, 0xF000F0, Text.literal("?"), y, 0xFFFFD200, 3f);
            case "d" -> label(m, v, 0xF000F0, Text.literal("!"), y, 0xFF40A0FF, 3f);
            case "q" -> label(m, v, 0xF000F0, Text.literal("?"), y, 0xFF9A9A9A, 3f);
            default -> {}
        }
    }

    /** Arms follow what the NPC holds and uses: a spear raised to strike, a bow drawn, a horn to the lips, a shield up. */
    private static net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose armPose(CorinthioNpcEntity e, net.minecraft.util.Hand hand) {
        var stack = e.getStackInHand(hand);
        if (stack.isEmpty()) return net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose.EMPTY;
        if (e.isUsingItem() && e.getActiveHand() == hand) {
            return switch (stack.getUseAction()) {
                case SPEAR -> net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose.THROW_SPEAR;
                case BOW -> net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose.BOW_AND_ARROW;
                case TOOT_HORN -> net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose.TOOT_HORN;
                case BLOCK -> net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose.BLOCK;
                default -> net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose.ITEM;
            };
        }
        return net.minecraft.client.render.entity.model.BipedEntityModel.ArmPose.ITEM;
    }

    private void label(MatrixStack m, VertexConsumerProvider v, int light, Text t, float y, int color, float scale) {
        m.push();
        m.translate(0, y, 0);
        m.multiply(dispatcher.getRotation());
        float s = 0.025f * scale;
        m.scale(s, -s, s);
        Matrix4f mat = m.peek().getPositionMatrix();
        TextRenderer tr = getTextRenderer();
        float x = -tr.getWidth(t) / 2f;
        int bg = scale > 1.5f ? 0 : (int) (MinecraftClient.getInstance().options.getTextBackgroundOpacity(0.25f) * 255f) << 24;
        tr.draw(t, x, 0, color, scale > 1.5f, mat, v, TextRenderer.TextLayerType.NORMAL, bg, light);
        m.pop();
    }
}
