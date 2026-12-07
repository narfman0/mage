package mage.cards.t;

import java.util.UUID;
import mage.abilities.Ability;
import mage.abilities.costs.common.PayVariableLifeCost;
import mage.abilities.dynamicvalue.DynamicValue;
import mage.abilities.dynamicvalue.common.GetXValue;
import mage.abilities.dynamicvalue.common.SignInversionDynamicValue;
import mage.abilities.effects.common.continuous.BoostAllEffect;
import mage.cards.CardImpl;
import mage.cards.CardSetInfo;
import mage.constants.CardType;
import mage.constants.Duration;
import mage.filter.StaticFilters;
import mage.game.Game;
import mage.game.permanent.Permanent;
import mage.players.Player;

/**
 *
 * @author LevelX2
 */
public final class ToxicDeluge extends CardImpl {

    private static final DynamicValue xValue = new SignInversionDynamicValue(GetXValue.instance);

    public ToxicDeluge(UUID ownerId, CardSetInfo setInfo) {
        super(ownerId,setInfo,new CardType[]{CardType.SORCERY},"{2}{B}");

        // As an additional cost to cast Toxic Deluge, pay X life.
        this.getSpellAbility().addCost(new ToxicDelugeCost());

        // All creatures get -X/-X until end of turn.
        this.getSpellAbility().addEffect(new BoostAllEffect(xValue, xValue, Duration.EndOfTurn, StaticFilters.FILTER_PERMANENT_ALL_CREATURES, false, null));
    }

    private ToxicDeluge(final ToxicDeluge card) {
        super(card);
    }

    @Override
    public ToxicDeluge copy() {
        return new ToxicDeluge(this);
    }
}

/**
 * Pay X life, with an AI hint: X is bought, not rolled. The computer pays the
 * highest toughness among its opponents' creatures that it can afford -- at most
 * half its life -- so X is exactly what clears what it can clear, and the same
 * board always gives the same X: the search scores the cast at the X the real
 * cast pays, and decides from that whether to cast at all.
 */
class ToxicDelugeCost extends PayVariableLifeCost {

    ToxicDelugeCost() {
        super(true);
    }

    private ToxicDelugeCost(final ToxicDelugeCost cost) {
        super(cost);
    }

    @Override
    public ToxicDelugeCost copy() {
        return new ToxicDelugeCost(this);
    }

    @Override
    public int announceXValue(Ability source, Game game) {
        Player controller = game.getPlayer(source.getControllerId());
        if (controller == null || !controller.isComputer()) {
            return super.announceXValue(source, game);
        }
        return chooseXAI(controller, source, game);
    }

    private int chooseXAI(Player controller, Ability source, Game game) {
        int min = getMinValue(source, game);
        int max = Math.min(getMaxValue(source, game), Math.max(0, controller.getLife() / 2));
        int x = 0;
        for (Permanent permanent : game.getBattlefield().getActivePermanents(
                StaticFilters.FILTER_PERMANENT_CREATURE, controller.getId(), source, game)) {
            if (!game.getOpponents(controller.getId()).contains(permanent.getControllerId())) {
                continue;
            }
            int toughness = permanent.getToughness().getValue();
            if (toughness <= max && toughness > x) {
                x = toughness;
            }
        }
        return Math.max(min, x);
    }
}
