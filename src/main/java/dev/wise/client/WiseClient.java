package dev.wise.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

public class WiseClient implements ClientModInitializer {

    static final Random RNG = new Random();
    static KeyMapping openKey, trigKey, aimKey;
    static boolean errorLogged = false;

    @Override
    public void onInitializeClient() {
        Cfg.load();
        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("wiseclient", "main"));
        openKey = new KeyMapping("key.wiseclient.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, cat);
        KeyMappingHelper.registerKeyMapping(openKey);
        // Toggle binds start unbound; set or clear them from the WiseClient GUI.
        trigKey = new KeyMapping("key.wiseclient.trigger", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), cat);
        aimKey = new KeyMapping("key.wiseclient.aim", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), cat);
        KeyMappingHelper.registerKeyMapping(trigKey);
        KeyMappingHelper.registerKeyMapping(aimKey);

        // Tick-only: nothing runs per rendered frame, so there is no FPS cost.
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            try {
                while (openKey.consumeClick()) {
                    if (mc.gui.screen() == null) mc.gui.setScreen(new WiseScreen());
                }
                if (mc.player == null || mc.level == null || mc.gameMode == null) return;
                if (mc.gui.screen() != null) return;
                while (trigKey.consumeClick()) {
                    Cfg.I.trigEnabled = !Cfg.I.trigEnabled;
                    notice(mc, "Triggerbot", Cfg.I.trigEnabled);
                }
                while (aimKey.consumeClick()) {
                    Cfg.I.aimEnabled = !Cfg.I.aimEnabled;
                    notice(mc, "Aim Assist", Cfg.I.aimEnabled);
                }
                Aim.tick(mc);
                Trigger.tick(mc);
            } catch (Throwable t) {
                if (!errorLogged) {
                    errorLogged = true;
                    t.printStackTrace();
                }
            }
        });
    }

    static void notice(Minecraft mc, String name, boolean on) {
        Cfg.save();
        if (Cfg.I.notify && mc.player != null) {
            mc.player.sendOverlayMessage(Component.literal("WiseClient: " + name + (on ? " ON" : " OFF")));
        }
    }

    // ------------------------------------------------------------------ config

    public static final class Cfg {
        static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
        static Cfg I = new Cfg();

        public boolean notify = true;

        // ---- Triggerbot (defaults = legit preset)
        public boolean trigEnabled = false;
        public int trigActivation = 1;        // 0 always, 1 hold attack
        public int trigWeapon = 1;            // 0 any, 1 sword/axe, 2 sword, 3 axe
        public boolean trigPlayersOnly = true;
        public boolean trigSkipUsing = true;
        public boolean trigVisible = true;
        public boolean trigCooldownCheck = true;
        public boolean trigInvisible = false;
        public boolean trigTeams = true;
        public boolean trigCreative = true;
        public int trigCritMode = 3;          // 0 off, 1 crit, 2 sprint, 3 smart
        public double trigReach = 2.95;
        public double trigMinDelay = 90;
        public double trigMaxDelay = 190;
        public double trigMaxCps = 11;
        public double trigHitChance = 93;
        public double trigHurtGate = 4;       // attack only when target hurtTime <= this (10 = off)
        public double trigCondTimeout = 250;  // ms before crit/sprint condition is waived (0 = never)
        public double trigCdMin = 0.93;
        public double trigCdMax = 1.0;

        // ---- Aim assist (defaults = legit preset)
        public boolean aimEnabled = false;
        public int aimActivation = 1;         // 0 always, 1 hold attack
        public int aimWeapon = 1;
        public boolean aimPlayersOnly = true;
        public boolean aimVisible = true;
        public boolean aimInvisible = false;
        public boolean aimTeams = true;
        public boolean aimCreative = true;
        public boolean aimSticky = true;
        public boolean aimStopOnTarget = true;
        public int aimPriority = 0;           // 0 crosshair, 1 distance, 2 health
        public int aimPoint = 0;              // 0 nearest, 1 body, 2 head
        public double aimRange = 4.0;
        public double aimFov = 50;
        public double aimStrength = 0.12;
        public double aimMaxSpeed = 5;
        public double aimVertical = 0.3;
        public double aimJitter = 0.2;
        public double aimDropout = 10;
        public double aimMargin = 0.1;
        public double aimEngageDelay = 120;
        public double aimRamp = 6;

        void trigLegit() {
            trigActivation = 1; trigWeapon = 1; trigPlayersOnly = true; trigSkipUsing = true;
            trigVisible = true; trigCooldownCheck = true; trigInvisible = false; trigTeams = true;
            trigCreative = true; trigCritMode = 3; trigReach = 2.95; trigMinDelay = 90; trigMaxDelay = 190;
            trigMaxCps = 11; trigHitChance = 93; trigHurtGate = 4; trigCondTimeout = 250;
            trigCdMin = 0.93; trigCdMax = 1.0;
        }

        void trigBlatant() {
            trigActivation = 0; trigWeapon = 0; trigPlayersOnly = true; trigSkipUsing = false;
            trigVisible = false; trigCooldownCheck = true; trigInvisible = true; trigTeams = true;
            trigCreative = false; trigCritMode = 0; trigReach = 3.5; trigMinDelay = 0; trigMaxDelay = 0;
            trigMaxCps = 20; trigHitChance = 100; trigHurtGate = 10; trigCondTimeout = 0;
            trigCdMin = 0.9; trigCdMax = 0.92;
        }

        void aimLegit() {
            aimActivation = 1; aimWeapon = 1; aimPlayersOnly = true; aimVisible = true; aimInvisible = false;
            aimTeams = true; aimCreative = true; aimSticky = true; aimStopOnTarget = true; aimPriority = 0;
            aimPoint = 0; aimRange = 4.0; aimFov = 50; aimStrength = 0.12; aimMaxSpeed = 5; aimVertical = 0.3;
            aimJitter = 0.2; aimDropout = 10; aimMargin = 0.1; aimEngageDelay = 120; aimRamp = 6;
        }

        void aimBlatant() {
            aimActivation = 0; aimWeapon = 0; aimPlayersOnly = true; aimVisible = false; aimInvisible = true;
            aimTeams = true; aimCreative = false; aimSticky = false; aimStopOnTarget = false; aimPriority = 0;
            aimPoint = 1; aimRange = 6.0; aimFov = 180; aimStrength = 0.5; aimMaxSpeed = 30; aimVertical = 1.0;
            aimJitter = 0.0; aimDropout = 0; aimMargin = 0.0; aimEngageDelay = 0; aimRamp = 0;
        }

        static Path path() {
            return FabricLoader.getInstance().getConfigDir().resolve("wiseclient.json");
        }

        static void load() {
            try {
                Path p = path();
                if (Files.exists(p)) {
                    Cfg c = GSON.fromJson(Files.readString(p), Cfg.class);
                    if (c != null) I = c;
                }
            } catch (Throwable t) {
                I = new Cfg();
            }
        }

        static void save() {
            try {
                Files.writeString(path(), GSON.toJson(I));
            } catch (Throwable ignored) {
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    static final String[] WEAPON_NAMES = {"Any", "Sword/Axe", "Sword", "Axe"};

    static boolean weaponOk(Player p, int mode) {
        if (mode == 0) return true;
        var s = p.getMainHandItem();
        boolean sword = s.is(ItemTags.SWORDS);
        boolean axe = s.is(ItemTags.AXES);
        return switch (mode) {
            case 1 -> sword || axe;
            case 2 -> sword;
            default -> axe;
        };
    }

    static boolean validTarget(Player self, Entity e, boolean playersOnly, boolean invisible,
                               boolean teams, boolean creative) {
        if (e == self || !(e instanceof LivingEntity le)) return false;
        if (!le.isAlive() || le.isSpectator()) return false;
        if (playersOnly && !(e instanceof Player)) return false;
        if (!invisible && e.isInvisible()) return false;
        if (teams && self.isAlliedTo(e)) return false;
        if (creative && e instanceof Player p && p.isCreative()) return false;
        return true;
    }

    /** Crit conditions (1.9+): falling, airborne, not sprinting, not climbing/swimming/riding. */
    static boolean critReady(Player p) {
        return !p.onGround() && p.getDeltaMovement().y < 0.0 && !p.isSprinting()
                && !p.isInWater() && !p.onClimbable() && !p.isPassenger();
    }

    /** In 1.9+ a crit and a sprint-hit are mutually exclusive, so "smart" takes whichever applies now. */
    static boolean condOk(Player p, int mode) {
        return switch (mode) {
            case 1 -> critReady(p);
            case 2 -> p.isSprinting();
            case 3 -> critReady(p) || p.isSprinting();
            default -> true;
        };
    }

    static Vec3 clampTo(AABB b, Vec3 v) {
        return new Vec3(Mth.clamp(v.x, b.minX, b.maxX), Mth.clamp(v.y, b.minY, b.maxY), Mth.clamp(v.z, b.minZ, b.maxZ));
    }

    // ------------------------------------------------------------------ triggerbot

    static final class Trigger {
        static Entity last;
        static long armedAt = -1;
        static long nextAllowed = 0;
        static long condSince = -1;
        static double cooldownNeeded = 0.93;

        static void reset() {
            last = null;
            armedAt = -1;
            condSince = -1;
        }

        static double delay() {
            Cfg c = Cfg.I;
            double lo = Math.min(c.trigMinDelay, c.trigMaxDelay);
            double hi = Math.max(c.trigMinDelay, c.trigMaxDelay);
            if (hi <= 0) return 0;
            double v = (lo + hi) / 2.0 + RNG.nextGaussian() * (hi - lo) / 4.0;
            return Mth.clamp(v, lo, hi);
        }

        static void tick(Minecraft mc) {
            Cfg c = Cfg.I;
            Player me = mc.player;
            if (!c.trigEnabled) { reset(); return; }
            if (c.trigActivation == 1 && !mc.options.keyAttack.isDown()) { reset(); return; }
            if (!(mc.hitResult instanceof EntityHitResult hit)) { reset(); return; }

            Entity t = hit.getEntity();
            if (!validTarget(me, t, c.trigPlayersOnly, c.trigInvisible, c.trigTeams, c.trigCreative)) { reset(); return; }
            if (!weaponOk(me, c.trigWeapon)) return;
            if (c.trigSkipUsing && me.isUsingItem()) return;
            if (hit.getLocation().distanceTo(me.getEyePosition()) > c.trigReach) return;
            if (c.trigVisible && !me.hasLineOfSight(t)) return;
            if (t instanceof LivingEntity le && le.hurtTime > Math.round(c.trigHurtGate)) return;

            long now = System.currentTimeMillis();
            if (t != last) {
                last = t;
                armedAt = now + (long) delay();
                condSince = -1;
            }
            if (now < armedAt || now < nextAllowed) return;
            if (c.trigCooldownCheck && me.getAttackStrengthScale(0.0F) < cooldownNeeded) return;

            if (!condOk(me, c.trigCritMode)) {
                if (condSince < 0) condSince = now;
                if (c.trigCondTimeout <= 0 || now - condSince < c.trigCondTimeout) return;
            }

            if (RNG.nextDouble() * 100.0 > c.trigHitChance) {
                armedAt = now + (long) delay();
                return;
            }

            mc.gameMode.attack(me, t);
            me.swing(InteractionHand.MAIN_HAND);

            condSince = -1;
            double cps = Math.max(1.0, c.trigMaxCps);
            nextAllowed = now + (long) (1000.0 / cps * (0.95 + RNG.nextDouble() * 0.3));
            double lo = Math.min(c.trigCdMin, c.trigCdMax), hi = Math.max(c.trigCdMin, c.trigCdMax);
            cooldownNeeded = lo + RNG.nextDouble() * (hi - lo);
            armedAt = now + (long) delay();
        }
    }

    // ------------------------------------------------------------------ aim assist

    static final class Aim {
        static Entity target;
        static long acquiredAt;
        static int ticksOn;

        static void reset() {
            target = null;
            ticksOn = 0;
        }

        static void tick(Minecraft mc) {
            Cfg c = Cfg.I;
            Player me = mc.player;
            if (!c.aimEnabled) { reset(); return; }
            if (c.aimActivation == 1 && !mc.options.keyAttack.isDown()) { reset(); return; }
            if (!weaponOk(me, c.aimWeapon)) { reset(); return; }

            Vec3 eye = me.getEyePosition();
            Vec3 look = me.getViewVector(1.0F);
            double range = c.aimRange;

            List<Entity> list = mc.level.getEntities(me, me.getBoundingBox().inflate(range + 1.0),
                    e -> validTarget(me, e, c.aimPlayersOnly, c.aimInvisible, c.aimTeams, c.aimCreative));

            Entity best = null;
            double bestScore = Double.MAX_VALUE, bestAng = 0, bYaw = 0, bPitch = 0;

            for (Entity e : list) {
                AABB box = e.getBoundingBox();
                double m = Math.min(c.aimMargin, Math.min(box.getXsize(), box.getYsize()) / 3.0);
                AABB in = box.deflate(Math.max(0.0, m));
                Vec3 center = in.getCenter();
                Vec3 p;
                if (c.aimPoint == 0) {
                    Vec3 ray = eye.add(look.scale(eye.distanceTo(center)));
                    p = clampTo(in, ray);
                } else if (c.aimPoint == 1) {
                    p = center;
                } else {
                    p = clampTo(in, new Vec3(center.x, e.getEyeY(), center.z));
                }

                double dist = eye.distanceTo(p);
                if (dist > range) continue;
                if (c.aimVisible && !me.hasLineOfSight(e)) continue;

                double dx = p.x - eye.x, dy = p.y - eye.y, dz = p.z - eye.z;
                double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
                double pitch = -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                double dYaw = Mth.wrapDegrees(yaw - me.getYRot());
                double dPitch = pitch - me.getXRot();
                double ang = Math.hypot(dYaw, dPitch);
                if (ang > c.aimFov / 2.0) continue;

                double score;
                if (c.aimPriority == 1) score = dist;
                else if (c.aimPriority == 2) score = (e instanceof LivingEntity le) ? le.getHealth() : 0.0;
                else score = ang;
                if (c.aimSticky && e == target) score -= 1.0e6;

                if (score < bestScore) {
                    bestScore = score;
                    best = e;
                    bestAng = ang;
                    bYaw = dYaw;
                    bPitch = dPitch;
                }
            }

            if (best == null) { reset(); return; }

            long now = System.currentTimeMillis();
            if (best != target) {
                target = best;
                acquiredAt = now;
                ticksOn = 0;
            }
            ticksOn++;
            if (now - acquiredAt < c.aimEngageDelay) return;
            if (bestAng < 0.05) return;
            if (RNG.nextDouble() * 100.0 < c.aimDropout) return;
            if (c.aimStopOnTarget && mc.hitResult instanceof EntityHitResult h && h.getEntity() == best) return;

            double ramp = c.aimRamp > 0 ? Math.min(1.0, ticksOn / c.aimRamp) : 1.0;
            double vary = (0.8 + RNG.nextDouble() * 0.4) * ramp;
            double sy = bYaw * c.aimStrength * vary;
            double sp = bPitch * c.aimStrength * vary * c.aimVertical;

            double mag = Math.hypot(sy, sp);
            double cap = c.aimMaxSpeed * (0.8 + RNG.nextDouble() * 0.4);
            if (mag > cap) {
                sy *= cap / mag;
                sp *= cap / mag;
            }

            sy += RNG.nextGaussian() * c.aimJitter * 0.5;
            sp += RNG.nextGaussian() * c.aimJitter * 0.35;

            // Snap to real mouse increments so rotations look like physical mouse input.
            double f = mc.options.sensitivity().get() * 0.6 + 0.2;
            double step = f * f * f * 8.0;
            double degPerPx = step * 0.15;
            int px = (int) Math.round(sy / degPerPx);
            int py = (int) Math.round(sp / degPerPx);
            if (px == 0 && py == 0) return;

            me.turn(px * step, py * step);
        }
    }

    // ------------------------------------------------------------------ gui

    static final class Slider extends AbstractSliderButton {
        private final String label;
        private final double min, max;
        private final int dec;
        private final DoubleConsumer set;

        Slider(int x, int y, int w, String label, double min, double max, int dec, double cur, DoubleConsumer set) {
            super(x, y, w, 20, Component.empty(), Mth.clamp((cur - min) / (max - min), 0.0, 1.0));
            this.label = label;
            this.min = min;
            this.max = max;
            this.dec = dec;
            this.set = set;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            if (label == null) return;
            double v = min + (max - min) * this.value;
            setMessage(Component.literal(label + ": " + String.format("%." + dec + "f", v)));
        }

        @Override
        protected void applyValue() {
            set.accept(min + (max - min) * this.value);
        }
    }

    interface Maker {
        AbstractWidget make(int x, int y, int w);
    }

    static final class WiseScreen extends Screen {
        private int tab = 0;
        private int page = 0;
        private KeyMapping listening = null;

        WiseScreen() {
            super(Component.literal("WiseClient"));
        }

        @Override
        protected void init() {
            rebuild();
        }

        private static Maker tgl(String label, BooleanSupplier get, Consumer<Boolean> set) {
            return (x, y, w) -> Button.builder(
                    Component.literal(label + ": " + (get.getAsBoolean() ? "ON" : "OFF")), btn -> {
                        boolean nv = !get.getAsBoolean();
                        set.accept(nv);
                        btn.setMessage(Component.literal(label + ": " + (nv ? "ON" : "OFF")));
                    }).bounds(x, y, w, 20).build();
        }

        private static Maker cyc(String label, String[] names, IntSupplier get, IntConsumer set) {
            return (x, y, w) -> Button.builder(
                    Component.literal(label + ": " + names[get.getAsInt() % names.length]), btn -> {
                        int nv = (get.getAsInt() + 1) % names.length;
                        set.accept(nv);
                        btn.setMessage(Component.literal(label + ": " + names[nv]));
                    }).bounds(x, y, w, 20).build();
        }

        private static Maker sld(String label, double min, double max, int dec, DoubleSupplier get, DoubleConsumer set) {
            return (x, y, w) -> new Slider(x, y, w, label, min, max, dec, get.getAsDouble(), set);
        }

        private Component bindLabel(KeyMapping km) {
            if (listening == km) return Component.literal("Press key (Esc = none)");
            return Component.literal("Bind: ").append(km.isUnbound() ? Component.literal("None") : km.getTranslatedKeyMessage());
        }

        private Maker bind(KeyMapping km) {
            return (x, y, w) -> Button.builder(bindLabel(km), btn -> {
                listening = km;
                btn.setMessage(bindLabel(km));
            }).bounds(x, y, w, 20).build();
        }

        private List<Maker> items() {
            Cfg c = Cfg.I;
            List<Maker> l = new ArrayList<>();
            if (tab == 0) {
                // page 1
                l.add(tgl("Triggerbot", () -> c.trigEnabled, v -> c.trigEnabled = v));
                l.add(bind(trigKey));
                l.add(cyc("Activation", new String[]{"Always", "Hold attack"}, () -> c.trigActivation, v -> c.trigActivation = v));
                l.add(cyc("Weapon", WEAPON_NAMES, () -> c.trigWeapon, v -> c.trigWeapon = v));
                l.add(tgl("Players only", () -> c.trigPlayersOnly, v -> c.trigPlayersOnly = v));
                l.add(tgl("Visible only", () -> c.trigVisible, v -> c.trigVisible = v));
                l.add(tgl("Cooldown check", () -> c.trigCooldownCheck, v -> c.trigCooldownCheck = v));
                l.add(cyc("Crit/Sprint", new String[]{"Off", "Crit", "Sprint", "Smart"}, () -> c.trigCritMode, v -> c.trigCritMode = v));
                // page 2
                l.add(sld("Reach", 2.5, 3.5, 2, () -> c.trigReach, v -> c.trigReach = v));
                l.add(sld("Min delay ms", 0, 300, 0, () -> c.trigMinDelay, v -> c.trigMinDelay = v));
                l.add(sld("Max delay ms", 0, 400, 0, () -> c.trigMaxDelay, v -> c.trigMaxDelay = v));
                l.add(sld("Max CPS", 4, 20, 0, () -> c.trigMaxCps, v -> c.trigMaxCps = v));
                l.add(sld("Hit chance %", 50, 100, 0, () -> c.trigHitChance, v -> c.trigHitChance = v));
                l.add(sld("Hurt-time gate", 0, 10, 0, () -> c.trigHurtGate, v -> c.trigHurtGate = v));
                l.add(sld("Cond timeout ms", 0, 600, 0, () -> c.trigCondTimeout, v -> c.trigCondTimeout = v));
                l.add(sld("Min cooldown", 0.8, 1.0, 2, () -> c.trigCdMin, v -> c.trigCdMin = v));
                // page 3
                l.add(sld("Max cooldown", 0.8, 1.0, 2, () -> c.trigCdMax, v -> c.trigCdMax = v));
                l.add(tgl("Invisible targets", () -> c.trigInvisible, v -> c.trigInvisible = v));
                l.add(tgl("Ignore teams", () -> c.trigTeams, v -> c.trigTeams = v));
                l.add(tgl("Ignore creative", () -> c.trigCreative, v -> c.trigCreative = v));
                l.add(tgl("Skip using item", () -> c.trigSkipUsing, v -> c.trigSkipUsing = v));
                l.add(tgl("Toggle notice", () -> c.notify, v -> c.notify = v));
            } else {
                // page 1
                l.add(tgl("Aim Assist", () -> c.aimEnabled, v -> c.aimEnabled = v));
                l.add(bind(aimKey));
                l.add(cyc("Activation", new String[]{"Always", "Hold attack"}, () -> c.aimActivation, v -> c.aimActivation = v));
                l.add(cyc("Weapon", WEAPON_NAMES, () -> c.aimWeapon, v -> c.aimWeapon = v));
                l.add(tgl("Players only", () -> c.aimPlayersOnly, v -> c.aimPlayersOnly = v));
                l.add(tgl("Visible only", () -> c.aimVisible, v -> c.aimVisible = v));
                l.add(sld("Range", 3.0, 6.0, 1, () -> c.aimRange, v -> c.aimRange = v));
                l.add(sld("FOV", 10, 180, 0, () -> c.aimFov, v -> c.aimFov = v));
                // page 2
                l.add(sld("Smoothing", 0.05, 0.5, 2, () -> c.aimStrength, v -> c.aimStrength = v));
                l.add(sld("Max speed", 1, 30, 1, () -> c.aimMaxSpeed, v -> c.aimMaxSpeed = v));
                l.add(sld("Vertical", 0.0, 1.0, 2, () -> c.aimVertical, v -> c.aimVertical = v));
                l.add(sld("Jitter", 0.0, 1.0, 2, () -> c.aimJitter, v -> c.aimJitter = v));
                l.add(sld("Dropout %", 0, 30, 0, () -> c.aimDropout, v -> c.aimDropout = v));
                l.add(sld("Edge margin", 0.0, 0.2, 2, () -> c.aimMargin, v -> c.aimMargin = v));
                l.add(cyc("Aim point", new String[]{"Nearest", "Body", "Head"}, () -> c.aimPoint, v -> c.aimPoint = v));
                l.add(tgl("Sticky target", () -> c.aimSticky, v -> c.aimSticky = v));
                // page 3
                l.add(sld("Engage delay ms", 0, 400, 0, () -> c.aimEngageDelay, v -> c.aimEngageDelay = v));
                l.add(sld("Ramp-up ticks", 0, 20, 0, () -> c.aimRamp, v -> c.aimRamp = v));
                l.add(tgl("Stop on target", () -> c.aimStopOnTarget, v -> c.aimStopOnTarget = v));
                l.add(tgl("Invisible targets", () -> c.aimInvisible, v -> c.aimInvisible = v));
                l.add(tgl("Ignore teams", () -> c.aimTeams, v -> c.aimTeams = v));
                l.add(tgl("Ignore creative", () -> c.aimCreative, v -> c.aimCreative = v));
                l.add(cyc("Priority", new String[]{"Crosshair", "Distance", "Health"}, () -> c.aimPriority, v -> c.aimPriority = v));
                l.add(tgl("Toggle notice", () -> c.notify, v -> c.notify = v));
            }
            return l;
        }

        private void rebuild() {
            this.clearWidgets();
            int w = 150, gap = 6;
            int left = this.width / 2 - w - gap / 2;
            int right = this.width / 2 + gap / 2;
            int y0 = Math.max(4, this.height / 2 - 84);

            // row 0: title + tabs
            int base = this.width / 2 - 153;
            Button title = Button.builder(Component.literal("WiseClient"), b -> {}).bounds(base, y0, 90, 20).build();
            title.active = false;
            addRenderableWidget(title);
            addRenderableWidget(Button.builder(Component.literal(tab == 0 ? "[Triggerbot]" : "Triggerbot"),
                    b -> { tab = 0; page = 0; rebuild(); }).bounds(base + 96, y0, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal(tab == 1 ? "[Aim Assist]" : "Aim Assist"),
                    b -> { tab = 1; page = 0; rebuild(); }).bounds(base + 202, y0, 100, 20).build());

            // row 1: presets
            addRenderableWidget(Button.builder(Component.literal("Preset: Legit"), b -> {
                if (tab == 0) Cfg.I.trigLegit(); else Cfg.I.aimLegit();
                rebuild();
            }).bounds(left, y0 + 24, w, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Preset: Blatant"), b -> {
                if (tab == 0) Cfg.I.trigBlatant(); else Cfg.I.aimBlatant();
                rebuild();
            }).bounds(right, y0 + 24, w, 20).build());

            // rows 2-5: settings, 8 per page
            List<Maker> items = items();
            int per = 8;
            int pages = Math.max(1, (items.size() + per - 1) / per);
            page = Mth.clamp(page, 0, pages - 1);
            for (int i = page * per; i < Math.min(items.size(), (page + 1) * per); i++) {
                int k = i - page * per;
                int x = (k % 2 == 0) ? left : right;
                int y = y0 + 48 + 24 * (k / 2);
                addRenderableWidget(items.get(i).make(x, y, w));
            }

            // row 6: page + done
            final int totalPages = pages;
            addRenderableWidget(Button.builder(Component.literal("Page " + (page + 1) + "/" + pages + "  >"),
                    b -> { page = (page + 1) % totalPages; rebuild(); }).bounds(left, y0 + 144, w, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Done"), b -> this.onClose())
                    .bounds(right, y0 + 144, w, 20).build());
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (listening != null) {
                int code = event.key();
                boolean clear = code == GLFW.GLFW_KEY_ESCAPE || code == GLFW.GLFW_KEY_BACKSPACE || code == GLFW.GLFW_KEY_DELETE;
                listening.setKey(clear ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(code));
                KeyMapping.resetMapping();
                Minecraft.getInstance().options.save();
                listening = null;
                rebuild();
                return true;
            }
            if (openKey != null && openKey.matches(event)) {
                this.onClose();
                return true;
            }
            return super.keyPressed(event);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void removed() {
            Cfg.save();
        }
    }
}
