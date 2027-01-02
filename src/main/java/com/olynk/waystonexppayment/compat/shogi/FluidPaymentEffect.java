package com.olynk.waystonexppayment.compat.shogi;

import java.util.List;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.olynk.waystonexppayment.config.XppSettings;
import com.olynk.waystonexppayment.payment.PaymentChain;

import net.blay09.mods.shogi.coercion.Coercion;
import net.blay09.mods.shogi.context.ShogiContext;
import net.blay09.mods.shogi.context.executor.aggregate.AggregateKey;
import net.blay09.mods.shogi.effect.EffectArgumentCodecs;
import net.blay09.mods.shogi.effect.ShogiEffect;
import net.blay09.mods.shogi.scope.ShogiScope;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * Shogi requirement effect that prices a teleport in XP and pays it from the tanks below either waystone first,
 * then from the player's own experience.
 *
 * <p>The effect only plans during evaluation. Draining the tanks and charging the player is registered with
 * {@link ShogiContext#consume}, which Shogi runs after every requirement succeeded and only for a deferred real
 * teleport - never for a simulated requirement preview.
 */
public record FluidPaymentEffect(ShogiEffect<?> xp) implements ShogiEffect<FluidPaymentInformation> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath("waystone_xp_payment", "fluid_payment");

    private static final AggregateKey<ShogiFluidPayments.Quote> PAYMENT_KEY = AggregateKey.of(
            Identifier.fromNamespaceAndPath("waystone_xp_payment", "fluid_payment_plan"));

    public static MapCodec<FluidPaymentEffect> mapCodec(ShogiScope scope) {
        return RecordCodecBuilder.mapCodec(instance -> instance.group(
                EffectArgumentCodecs.effectOrConstant(scope).fieldOf("xp").forGetter(FluidPaymentEffect::xp)
        ).apply(instance, FluidPaymentEffect::new));
    }

    @Override
    public Identifier identifier() {
        return ID;
    }

    @Override
    public List<ShogiEffect<?>> nestedEffects() {
        return List.of(xp);
    }

    @Override
    public Either<FluidPaymentInformation, Object> apply(ShogiContext context) {
        if (!(context.entity() instanceof ServerPlayer player)) {
            return Either.left(new FluidPaymentInformation(0, 0, 0, 0));
        }
        int required = xp.apply(context).mapLeft(Coercion.NON_NEGATIVE_INT).orThrow();
        if (required <= 0
                || (XppSettings.current().skipPaymentInCreative() && player.getAbilities().instabuild)) {
            return Either.left(new FluidPaymentInformation(0, 0, 0, 0));
        }
        // Quote lazily: it can publish tank state to the ledger, which must not happen for a cached duplicate
        // effect call or a preview that never commits.
        Either<FluidPaymentInformation, Object> outcome = context.statefulAggregate(
                PAYMENT_KEY, () -> ShogiFluidPayments.quote(player, context, required), q -> {
            PaymentChain plan = q.plan();
            FluidPaymentInformation info = new FluidPaymentInformation(
                    plan.costXp(), plan.xpFromTanks(), plan.xpFromPlayer(), plan.missingXp());
            return plan.affordable()
                    ? Either.<FluidPaymentInformation, Object>left(info)
                    : Either.<FluidPaymentInformation, Object>right(info);
        });
        if (outcome.left().isPresent()) {
            context.consume(PAYMENT_KEY, q -> ShogiFluidPayments.charge(player, q));
        }
        return outcome;
    }
}
