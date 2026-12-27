package com.example.stackmod;

import com.example.stackmod.mixin.LivingEntityAccessor;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

import java.util.EnumMap;

public class StackMod implements ModInitializer {
    @Override
    public void onInitialize() {
        Stacks.init();

        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            long time = level.getGameTime();
            if (time % 20 == 0) Stacks.mergeItems(level);
            if (time % 40 == 0) Stacks.mergeMobs(level);
        });

        // ให้อาหารหรือตัดขน: แยกเฉพาะตัวที่ถูกคลิกออกมา แล้วปล่อยให้เกมทำงานตามปกติ
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!(world instanceof ServerLevel level) || !(entity instanceof Mob mob) || player.isSpectator()) {
                return InteractionResult.PASS;
            }
            ItemStack held = player.getItemInHand(hand);
            if (mob instanceof Animal animal && animal.isFood(held) && animal.getAge() == 0 && animal.canFallInLove()) {
                Stacks.splitOne(level, mob);
                Stacks.pauseMerge(mob);
            } else if (mob instanceof Sheep sheep && held.is(Items.SHEARS) && sheep.readyForShearing()) {
                Stacks.splitOne(level, mob);
            }
            return InteractionResult.PASS;
        });

        // ตัวที่ซ้อนกันอยู่ "ตาย" หนึ่งครั้ง = ดรอปของ 1 ตัว แล้วจำนวนลดลง 1
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (!(entity instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return true;
            int count = Stacks.get(mob);
            // /kill และตกโลก ให้หายทั้งกอง
            if (count <= 1 || source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) return true;

            EnumMap<EquipmentSlot, ItemStack> gear = new EnumMap<>(EquipmentSlot.class);
            for (EquipmentSlot slot : EquipmentSlot.values()) gear.put(slot, mob.getItemBySlot(slot).copy());

            ((LivingEntityAccessor) mob).stackmod$dropAllDeathLoot(level, source);

            gear.forEach(mob::setItemSlot);
            mob.setHealth(mob.getMaxHealth());
            mob.clearFire();
            Stacks.setMob(mob, count - 1);
            return false;
        });
    }
}
