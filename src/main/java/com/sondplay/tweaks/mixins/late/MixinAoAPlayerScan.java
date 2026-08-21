package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Answers "which players are near me" from the player list instead of walking every chunk in a box.
 *
 * WHAT THESE 36 CLASSES DO. Each one opens its `onLivingUpdate` with
 * `world.getEntitiesWithinAABB(EntityPlayer.class, boundingBox.expand(r, r, r))` — no side check, no
 * distance check, no cooldown. It is the first instruction after the super call, so it runs on the
 * client and on the server, every tick, for every one of them that exists. The radii go up to 30.
 *
 * WHY THE REPLACEMENT IS EXACT. Vanilla's scan does two things: it walks the chunks the box covers,
 * collecting entities whose class is assignable to the requested one, and it keeps those whose
 * bounding box intersects the query box. For `EntityPlayer.class` the first half is answered
 * completely by `world.playerEntities`, which is that list and nothing else, and the second half is
 * the same `intersectsWith` call. Same members, same test, same result.
 *
 * A player is never in an unloaded chunk, so there is no case where the chunk walk finds one the
 * list does not.
 *
 * ORDER. The list comes out in join order rather than chunk order. That is the one observable
 * difference, so it was checked rather than assumed: of these 36 classes, 25 iterate the whole
 * result and 5 read only `size()`. None indexes into it. Order cannot matter.
 *
 * OTHER CLASSES PASS THROUGH UNTOUCHED. Several of these scan for something that is not a player —
 * the rune templars look for their own lifeform first, `EntityGhastus` looks for `EntityMob`. The
 * guard is on the requested class, so those calls reach vanilla exactly as before. It also means
 * the templars keep one of their two scans; the radius-30 one is replaced, the radius-10 one is not.
 *
 * `require = 0`: a class that stops making this call in a future AoA build silently opts out rather
 * than refusing to boot.
 */
@Mixin(targets = {
        "net.nevermine.mob.entity.abyss.EntityDistorter",
        "net.nevermine.mob.entity.abyss.EntityJawe",
        "net.nevermine.mob.entity.barathos.EntityArkback",
        "net.nevermine.mob.entity.barathos.EntityEilosapien",
        "net.nevermine.mob.entity.barathos.EntityTorano",
        "net.nevermine.mob.entity.crystevia.EntityConstructMind",
        "net.nevermine.mob.entity.dustopia.EntityArkzyne",
        "net.nevermine.mob.entity.dustopia.EntityCrusilisk",
        "net.nevermine.mob.entity.haven.EntityOrbiter",
        "net.nevermine.mob.entity.haven.EntitySceptron",
        "net.nevermine.mob.entity.lborean.EntityPoseido",
        "net.nevermine.mob.entity.lelyetia.EntityGrobbler",
        "net.nevermine.mob.entity.lunalus.EntityExplodot",
        "net.nevermine.mob.entity.mysterium.EntityFungung",
        "net.nevermine.mob.entity.night.EntityDicer",
        "net.nevermine.mob.entity.night.EntityNightWatcher",
        "net.nevermine.mob.entity.overworld.EntityDeathHunter",
        "net.nevermine.mob.entity.overworld.EntityKingCharger",
        "net.nevermine.mob.entity.overworld.EntityRoloscope",
        "net.nevermine.mob.entity.overworld.EntityWalker",
        "net.nevermine.mob.entity.runandor.templar.EntityRuneTemplarBlue",
        "net.nevermine.mob.entity.runandor.templar.EntityRuneTemplarGreen",
        "net.nevermine.mob.entity.runandor.templar.EntityRuneTemplarRed",
        "net.nevermine.mob.entity.runandor.templar.EntityRuneTemplarYellow",
        "net.nevermine.mob.entity.shyrelands.EntityAxiolight",
        "net.nevermine.mob.entity.shyrelands.EntityLuxocron",
        "net.nevermine.mob.entity.shyrelands.EntitySysker",
        "net.nevermine.mob.entity.voxponds.EntityAlarmo",
        "net.nevermine.mob.entity.voxponds.EntityToxxulous",
        "net.nevermine.boss.baroness.EntityBaronBomb",
        "net.nevermine.boss.craexxeus.EntityCraexxeus",
        "net.nevermine.boss.craexxeus.EntityXxeus",
        "net.nevermine.boss.immortal.EntityFlash",
        "net.nevermine.boss.immortal.EntityKlobber",
        "net.nevermine.boss.kror.EntityKror",
        "net.nevermine.boss.tyrosaur.EntityTyrosaur"
}, remap = false)
public abstract class MixinAoAPlayerScan {

    @Redirect(
        method = "func_70636_d",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/World;func_72872_a"
                   + "(Ljava/lang/Class;Lnet/minecraft/util/AxisAlignedBB;)Ljava/util/List;"),
        require = 0)
    private List<?> sondplaytweaks$playersOnly(World world, Class<?> type, AxisAlignedBB box) {
        if (!Cfg.aoaPlayerScan || type != EntityPlayer.class) {
            return world.func_72872_a(type, box);
        }

        List<?> players = world.field_73010_i;
        List<Entity> found = null;
        for (int i = 0; i < players.size(); i++) {
            Entity player = (Entity) players.get(i);
            if (player.field_70121_D != null && player.field_70121_D.func_72326_a(box)) {
                if (found == null) found = new ArrayList<Entity>(2);
                found.add(player);
            }
        }

        Stats.aoaPlayerScanAvoided.increment();
        return found == null ? Collections.emptyList() : found;
    }
}
