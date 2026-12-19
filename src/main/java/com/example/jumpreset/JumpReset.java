package com.example.jumpreset;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.potion.Potion;
import net.minecraft.util.ChatComponentText;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import org.lwjgl.input.Keyboard;

@Mod(modid = JumpReset.MODID, name = "JumpReset", version = "1.1", clientSideOnly = true)
public class JumpReset {
    public static final String MODID = "jumpreset";

    private static final int MIN_DELAY = 0; // ticks
    private static final int MAX_DELAY = 8; // 8 ticks = 400 ms

    // A hurt animation within this many ticks of a big fall counts as fall damage.
    private static final int FALL_WINDOW_TICKS = 20;

    // After a real hit, how many ticks to wait for the knockback velocity to arrive.
    private static final int VERTICAL_WINDOW_TICKS = 4;
    private static final double[] VERTICAL_STEPS = {1.0, 0.75, 0.5, 0.25};

    private final Minecraft mc = Minecraft.getMinecraft();
    private KeyBinding toggleKey;
    private KeyBinding delayUpKey;
    private KeyBinding delayDownKey;
    private KeyBinding verticalKey;

    private boolean enabled = true;
    private int delayTicks = 4; // 4 ticks = 200 ms (1 tick = 50 ms)
    private int verticalIndex = 2; // 50%

    private boolean pending = false;
    private int delayLeft = 0;
    private int lastHurtTime = 0;
    private float lastHealth = -1f;

    private int verticalLeft = 0;

    private int tick = 0;
    private int bigFallTick = -1000;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        toggleKey = new KeyBinding("Toggle Jump Reset", Keyboard.KEY_J, "JumpReset");
        delayUpKey = new KeyBinding("Delay +50ms", Keyboard.KEY_RBRACKET, "JumpReset");
        delayDownKey = new KeyBinding("Delay -50ms", Keyboard.KEY_LBRACKET, "JumpReset");
        verticalKey = new KeyBinding("Cycle Vertical Reduction", Keyboard.KEY_V, "JumpReset");
        ClientRegistry.registerKeyBinding(toggleKey);
        ClientRegistry.registerKeyBinding(delayUpKey);
        ClientRegistry.registerKeyBinding(delayDownKey);
        ClientRegistry.registerKeyBinding(verticalKey);
        MinecraftForge.EVENT_BUS.register(this);
    }

    private void say(String msg) {
        if (mc.thePlayer != null) {
            mc.thePlayer.addChatMessage(new ChatComponentText("\u00a77[\u00a7bJumpReset\u00a77] " + msg));
        }
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent e) {
        if (toggleKey.isPressed()) {
            enabled = !enabled;
            say(enabled ? "\u00a7aON" : "\u00a7cOFF");
        }
        if (delayUpKey.isPressed()) {
            if (delayTicks < MAX_DELAY) delayTicks++;
            say("\u00a7fDelay: \u00a7b" + (delayTicks * 50) + " ms");
        }
        if (delayDownKey.isPressed()) {
            if (delayTicks > MIN_DELAY) delayTicks--;
            say("\u00a7fDelay: \u00a7b" + (delayTicks * 50) + " ms");
        }
        if (verticalKey.isPressed()) {
            verticalIndex = (verticalIndex + 1) % VERTICAL_STEPS.length;
            say("\u00a7fVertical: \u00a7b" + (int) (VERTICAL_STEPS[verticalIndex] * 100) + "%");
        }
    }

    @SubscribeEvent
    public void onLivingUpdate(LivingEvent.LivingUpdateEvent e) {
        if (!(e.entity instanceof EntityPlayerSP)) return;
        EntityPlayerSP p = (EntityPlayerSP) e.entity;

        // Remember when you were last falling far enough to take fall damage.
        if (p.fallDistance > 3.0f) {
            bigFallTick = tick;
        }
        tick++;

        int hurt = p.hurtTime;
        float health = p.getHealth();
        float healthLost = (lastHealth < 0f) ? 0f : lastHealth - health;
        lastHealth = health;

        // Fresh hurt animation: arm the jump only if it looks like a real hit.
        if (hurt > lastHurtTime) {
            boolean fromFall = (tick - bigFallTick) <= FALL_WINDOW_TICKS;
            // Poison ticks for 1 HP and gives no knockback, so ignore those.
            boolean fromPoison = p.isPotionActive(Potion.poison) && healthLost <= 1.0f;
            boolean realHit = enabled && !p.isBurning() && !fromFall && !fromPoison;

            pending = realHit && canJump(p);
            delayLeft = delayTicks;
            verticalLeft = realHit ? VERTICAL_WINDOW_TICKS : 0;
        }
        lastHurtTime = hurt;

        // Scale down upward knockback once the velocity packet has landed.
        if (enabled && verticalLeft > 0) {
            verticalLeft--;
            double mult = VERTICAL_STEPS[verticalIndex];
            if (mult < 1.0 && p.motionY > 0.1 && !p.capabilities.isFlying) {
                p.motionY *= mult;
                verticalLeft = 0; // only apply once per hit
            }
        }

        if (!enabled) { pending = false; return; }
        if (!pending) return;
        if (delayLeft > 0) { delayLeft--; return; }

        pending = false;
        // Checked again right now, so a delayed jump never happens in mid-air.
        if (!p.isBurning() && !p.isPotionActive(Potion.poison) && canJump(p)) {
            p.jump();
        }
    }

    private boolean canJump(EntityPlayerSP p) {
        return p.onGround
                && !p.isInWater()
                && !p.isInLava()
                && !p.isOnLadder()
                && !p.isSneaking()
                && !p.capabilities.isFlying
                && p.ridingEntity == null
                && mc.currentScreen == null;
    }
}
