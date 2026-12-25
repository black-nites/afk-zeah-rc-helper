package com.sketti.afkzeahrchelper;

import com.google.inject.Provides;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.Tile;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.StatChanged;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;

/**
 * AFK helper for dense runestone mining (Arceuus dense essence mine). Blacks out the
 * screen while you're mining and wakes it the instant the rock actually depletes.
 *
 * Depletion is a per-action chance (not a timer), so "time remaining" is a typical-case
 * (median) estimate that keeps repeating if a rock outlasts it -- it never claims a depletion
 * it hasn't actually confirmed. The real object-id flip is what always wins and wakes
 * the screen.
 */
@PluginDescriptor(
	name = "AFK Zeah RC Helper",
	description = "Blacks out the screen while mining dense runestone, wakes it when the rock actually depletes",
	tags = {"afk", "mining", "runecrafting", "zeah", "kourend", "arceuus", "overlay", "timer"}
)
public class AfkZeahRcHelperPlugin extends Plugin
{
	/** Active object id -> the depleted id it turns into. Each tier has a few cosmetic variant ids that share one depleted id. */
	static final Map<Integer, Integer> MINE_TO_DEPLETED = new HashMap<>();
	static
	{
		MINE_TO_DEPLETED.put(8975, 8976);
		MINE_TO_DEPLETED.put(8981, 8976);
		MINE_TO_DEPLETED.put(10796, 8976);
		MINE_TO_DEPLETED.put(8977, 8978);
		MINE_TO_DEPLETED.put(10797, 8978);
		MINE_TO_DEPLETED.put(10798, 8978);
		MINE_TO_DEPLETED.put(8979, 8980);
		MINE_TO_DEPLETED.put(10799, 8980);
		MINE_TO_DEPLETED.put(10800, 8980);
	}

	/**
	 * Every "HUMAN_MINING_*PICKAXE*" animation id AnimationID.gameval defines (pickaxe tier,
	 * cosmetic variant, wall-mining pose, etc.), listed explicitly as a plain list rather than
	 * discovered at runtime, since plugin-hub plugins must not inspect classes dynamically. Dense
	 * essence also requires a chisel step between mining actions (mine -> chisel -> mine), a
	 * completely different animation, so those three ids (ARCEUUS_CHISEL_ESSENCE/ESSENCEBLOCK/
	 * ESSENCE_PRIORITY) are included too so the overlay doesn't flicker off during every chisel step.
	 */
	private static final Set<Integer> MINING_ANIMATION_IDS = Set.of(
		AnimationID.HUMAN_MINING_DRAGON_PICKAXE_PRETTY_WALL, AnimationID.HUMAN_MINING_RUNE_PICKAXE, AnimationID.HUMAN_MINING_BRONZE_PICKAXE,
		AnimationID.HUMAN_MINING_IRON_PICKAXE, AnimationID.HUMAN_MINING_STEEL_PICKAXE, AnimationID.HUMAN_MINING_ADAMANT_PICKAXE,
		AnimationID.HUMAN_MINING_MITHRIL_PICKAXE, AnimationID.HUMAN_MINING_DRAGON_PICKAXE_PRETTY, AnimationID.HUMAN_MINING_DRAGON_PICKAXE_PRETTY_NOREACHFORWARD,
		AnimationID.HUMAN_MINING_BLACK_PICKAXE_WALL, AnimationID.HUMAN_MINING_BLACK_PICKAXE, AnimationID.HUMAN_MINING_INFERNAL_PICKAXE_WALL,
		AnimationID.HUMAN_MINING_INFERNAL_PICKAXE, AnimationID.HUMAN_MINING_INFERNAL_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_BLACK_PICKAXE_NOREACHFORWARD,
		AnimationID.HUMAN_MINING_RUNE_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_BRONZE_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_IRON_PICKAXE_NOREACHFORWARD,
		AnimationID.HUMAN_MINING_STEEL_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_ADAMANT_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_MITHRIL_PICKAXE_NOREACHFORWARD,
		AnimationID.HUMAN_MINING_RUNE_PICKAXE_WALL, AnimationID.HUMAN_MINING_BRONZE_PICKAXE_WALL, AnimationID.HUMAN_MINING_IRON_PICKAXE_WALL,
		AnimationID.HUMAN_MINING_STEEL_PICKAXE_WALL, AnimationID.HUMAN_MINING_ADAMANT_PICKAXE_WALL, AnimationID.HUMAN_MINING_MITHRIL_PICKAXE_WALL,
		AnimationID.HUMAN_MINING_DRAGON_PICKAXE_WALL, AnimationID.HUMAN_MINING_DRAGON_PICKAXE, AnimationID.HUMAN_MINING_DRAGON_PICKAXE_NOREACHFORWARD,
		AnimationID.HUMAN_MINING_3A_PICKAXE_WALL, AnimationID.HUMAN_MINING_3A_PICKAXE, AnimationID.HUMAN_MINING_3A_PICKAXE_NOREACHFORWARD,
		AnimationID.HUMAN_MINING_GILDED_PICKAXE_WALL, AnimationID.HUMAN_MINING_GILDED_PICKAXE, AnimationID.HUMAN_MINING_GILDED_PICKAXE_NOREACHFORWARD,
		AnimationID.HUMAN_MINING_ZALCANO_PICKAXE_WALL, AnimationID.HUMAN_MINING_CRYSTAL_PICKAXE_WALL, AnimationID.HUMAN_MINING_ZALCANO_PICKAXE,
		AnimationID.HUMAN_MINING_CRYSTAL_PICKAXE, AnimationID.HUMAN_MINING_GAUNTLET_PICKAXE_HM, AnimationID.HUMAN_MINING_ZALCANO_PICKAXE_NOREACHFORWARD,
		AnimationID.HUMAN_MINING_CRYSTAL_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_ZALCANO_BRONZE_PICKAXE, AnimationID.HUMAN_MINING_ZALCANO_IRON_PICKAXE,
		AnimationID.HUMAN_MINING_ZALCANO_BLACK_PICKAXE, AnimationID.HUMAN_MINING_ZALCANO_STEEL_PICKAXE, AnimationID.HUMAN_MINING_ZALCANO_MITHRIL_PICKAXE,
		AnimationID.HUMAN_MINING_ZALCANO_ADAMANT_PICKAXE, AnimationID.HUMAN_MINING_ZALCANO_RUNE_PICKAXE, AnimationID.HUMAN_MINING_ZALCANO_GILDED_PICKAXE,
		AnimationID.HUMAN_MINING_ZALCANO_DRAGON_PICKAXE, AnimationID.HUMAN_MINING_ZALCANO_DRAGON_PICKAXE_PRETTY, AnimationID.HUMAN_MINING_ZALCANO_ZALCANO_PICKAXE,
		AnimationID.HUMAN_MINING_ZALCANO_INFERNAL_PICKAXE, AnimationID.HUMAN_MINING_ZALCANO_3A_PICKAXE, AnimationID.HUMAN_MINING_ZALCANO_CRYSTAL_PICKAXE,
		AnimationID.HUMAN_MINING_LEAGUE_TRAILBLAZER_PICKAXE_WALL, AnimationID.HUMAN_MINING_LEAGUE_TRAILBLAZER_PICKAXE, AnimationID.HUMAN_MINING_LEAGUE_TRAILBLAZER_PICKAXE_NOREACHFORWARD,
		AnimationID.HUMAN_MINING_ZALCANO_LEAGUE_TRAILBLAZER_PICKAXE, AnimationID.HUMAN_MINING_TRAILBLAZER_PICKAXE_NO_INFERNAL_WALL, AnimationID.HUMAN_MINING_TRAILBLAZER_PICKAXE_NO_INFERNAL,
		AnimationID.HUMAN_MINING_TRAILBLAZER_PICKAXE_NO_INFERNAL_NOREACHFORWARD, AnimationID.HUMAN_MINING_ZALCANO_TRAILBLAZER_PICKAXE_NO_INFERNAL, AnimationID.HUMAN_MINING_HET_BRONZE_PICKAXE,
		AnimationID.HUMAN_MINING_HET_IRON_PICKAXE, AnimationID.HUMAN_MINING_HET_BLACK_PICKAXE, AnimationID.HUMAN_MINING_HET_STEEL_PICKAXE,
		AnimationID.HUMAN_MINING_HET_MITHRIL_PICKAXE, AnimationID.HUMAN_MINING_HET_ADAMANT_PICKAXE, AnimationID.HUMAN_MINING_HET_RUNE_PICKAXE,
		AnimationID.HUMAN_MINING_HET_GILDED_PICKAXE, AnimationID.HUMAN_MINING_HET_DRAGON_PICKAXE, AnimationID.HUMAN_MINING_HET_DRAGON_PICKAXE_PRETTY,
		AnimationID.HUMAN_MINING_HET_ZALCANO_PICKAXE, AnimationID.HUMAN_MINING_HET_INFERNAL_PICKAXE, AnimationID.HUMAN_MINING_HET_3A_PICKAXE,
		AnimationID.HUMAN_MINING_HET_CRYSTAL_PICKAXE, AnimationID.HUMAN_MINING_HET_LEAGUE_TRAILBLAZER_PICKAXE, AnimationID.HUMAN_MINING_HET_TRAILBLAZER_PICKAXE_NO_INFERNAL,
		AnimationID.HUMAN_MINING_TRAILBLAZER_PICKAXE_WALL, AnimationID.HUMAN_MINING_TRAILBLAZER_RELOADED_PICKAXE_WALL, AnimationID.HUMAN_MINING_TRAILBLAZER_RELOADED_PICKAXE_NO_INFERNAL_WALL,
		AnimationID.HUMAN_MINING_TRAILBLAZER_PICKAXE, AnimationID.HUMAN_MINING_TRAILBLAZER_RELOADED_PICKAXE, AnimationID.HUMAN_MINING_TRAILBLAZER_RELOADED_PICKAXE_NO_INFERNAL,
		AnimationID.HUMAN_MINING_HET_TRAILBLAZER_PICKAXE, AnimationID.HUMAN_MINING_HET_TRAILBLAZER_RELOADED_PICKAXE, AnimationID.HUMAN_MINING_HET_TRAILBLAZER_RELOADED_PICKAXE_NO_INFERNAL,
		AnimationID.HUMAN_MINING_TRAILBLAZER_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_TRAILBLAZER_RELOADED_PICKAXE_NOREACHFORWARD, AnimationID.HUMAN_MINING_TRAILBLAZER_RELOADED_PICKAXE_NO_INFERNAL_NOREACHFORWARD,
		AnimationID.HUMAN_MINING_ZALCANO_TRAILBLAZER_PICKAXE, AnimationID.HUMAN_MINING_ZALCANO_TRAILBLAZER_RELOADED_PICKAXE, AnimationID.HUMAN_MINING_ZALCANO_TRAILBLAZER_RELOADED_PICKAXE_NO_INFERNAL,
		AnimationID.ARCEUUS_CHISEL_ESSENCE, AnimationID.ARCEUUS_CHISEL_ESSENCEBLOCK, AnimationID.ARCEUUS_CHISEL_ESSENCE_PRIORITY
	);

	private static final String CHIP_OPTION = "Chip";
	private static final double TICK_SECONDS = 0.6;
	private static final double ACTION_TICKS = 9; // ~5.4s gather time per action
	private static final int ANIMATION_GRACE_TICKS = 3; // bridges the brief idle gap between successive swings

	// Two known survival-chance points (level -> depletion-survival chance); linear interpolation
	// between them is an estimate, not an exact formula.
	private static final int LEVEL_LOW = 38;
	private static final int LEVEL_HIGH = 99;
	private static final double SURVIVAL_LOW = 0.8554;
	private static final double SURVIVAL_HIGH = 0.9023;

	enum State
	{
		IDLE,
		MINING,
		AWAKE
	}

	@Inject
	private Client client;

	@Inject
	private AfkZeahRcHelperConfig config;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private AfkZeahRcHelperOverlay overlay;

	private static final int ARRIVE_RADIUS = 2;
	private static final int DEPART_RADIUS = 8;
	private static final int MAX_TRAVEL_TICKS = 50; // ~30s grace to walk to a clicked-but-distant rock

	private State state = State.IDLE;
	private WorldPoint trackedLocation;
	private Integer trackedMineId;
	private int estimateTicksTotal;
	private int ticksElapsed;
	private int ticksSinceNotMining;
	private int activationTicksElapsed;
	private boolean hasArrived;
	private int tickCyclePosition;
	private int lastMiningXp = -1;
	private int ticksSinceMiningAnimation = ANIMATION_GRACE_TICKS + 1;

	@Provides
	AfkZeahRcHelperConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(AfkZeahRcHelperConfig.class);
	}

	@Override
	protected void startUp()
	{
		overlayManager.add(overlay);
		reset();
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(overlay);
		reset();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() != GameState.LOGGED_IN)
		{
			reset();
		}
	}

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		if (!config.enabled())
		{
			return;
		}
		boolean isChipOnMineableRock = CHIP_OPTION.equalsIgnoreCase(event.getMenuOption())
			&& MINE_TO_DEPLETED.containsKey(event.getId());
		if (!isChipOnMineableRock)
		{
			if (state == State.MINING && isWorldInteraction(event))
			{
				reset();
			}
			return;
		}
		int mineId = event.getId();
		int worldX = client.getTopLevelWorldView().getBaseX() + event.getParam0();
		int worldY = client.getTopLevelWorldView().getBaseY() + event.getParam1();
		int plane = client.getTopLevelWorldView().getPlane();

		trackedLocation = new WorldPoint(worldX, worldY, plane);
		trackedMineId = mineId;
		estimateTicksTotal = estimateTicks();
		ticksElapsed = 0;
		activationTicksElapsed = 0;
		ticksSinceNotMining = 0;
		hasArrived = false;
		tickCyclePosition = 0;
		lastMiningXp = client.getSkillExperience(Skill.MINING);
		ticksSinceMiningAnimation = ANIMATION_GRACE_TICKS + 1;
		state = State.MINING;
	}

	/** Is the player actively gathering -- a pickaxe swing or a chisel step -- not just standing/walking? */
	private boolean isPlayingMiningAnimation()
	{
		Player localPlayer = client.getLocalPlayer();
		return localPlayer != null && MINING_ANIMATION_IDS.contains(localPlayer.getAnimation());
	}

	/**
	 * A click elsewhere while actively tracking a rock (a different object, an NPC, the ground,
	 * walking manually) means the player left to do something else -- undim right away rather than
	 * waiting for the distance/travel-timeout fallback in abandoned() to catch up.
	 */
	private static boolean isWorldInteraction(MenuOptionClicked event)
	{
		String name = event.getMenuAction().name();
		return name.equals("WALK") || name.startsWith("GAME_OBJECT_") || name.startsWith("NPC_")
			|| name.startsWith("PLAYER_") || name.startsWith("GROUND_ITEM_");
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		if (state != State.MINING || event.getSkill() != Skill.MINING)
		{
			return;
		}
		int xp = event.getXp();
		if (lastMiningXp >= 0 && xp > lastMiningXp)
		{
			// A real gather just landed; resync the pie to it instead of drifting on the average.
			tickCyclePosition = 0;
		}
		lastMiningXp = xp;
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		if (!config.enabled() || state == State.IDLE)
		{
			return;
		}

		if (state == State.MINING)
		{
			boolean wasArrived = hasArrived;
			if (abandoned())
			{
				reset();
				return;
			}
			if (!wasArrived && hasArrived)
			{
				// Start the activation-delay countdown from actual arrival, not from the click --
				// walking over must not eat into the grace period before the screen blacks out.
				activationTicksElapsed = 0;
			}
			if (isPlayingMiningAnimation())
			{
				ticksSinceMiningAnimation = 0;
			}
			else
			{
				ticksSinceMiningAnimation++;
			}
			if (isTrackedTileDepleted())
			{
				wake();
				return;
			}
			activationTicksElapsed++;
			ticksElapsed++;
			tickCyclePosition++;
			if (ticksElapsed >= estimateTicksTotal)
			{
				// Memoryless: the real average time-to-deplete doesn't shrink to zero, so the
				// estimate restarts rather than claiming a depletion we haven't confirmed.
				ticksElapsed = 0;
				estimateTicksTotal = estimateTicks();
			}
			return;
		}

		if (state == State.AWAKE)
		{
			ticksSinceNotMining++;
			if (ticksSinceNotMining * TICK_SECONDS >= config.hideDelay())
			{
				reset();
			}
		}
	}

	/**
	 * The rock never actually despawns/respawns as a different object -- it's a per-player
	 * varbit-driven impostor swap on the same tile object, like a multi-state door. So state has
	 * to be read fresh from the scene each tick and resolved through getImpostor(), not waited for
	 * as a spawn event.
	 */
	private boolean isTrackedTileDepleted()
	{
		if (trackedLocation == null || trackedMineId == null)
		{
			return false;
		}
		Integer depletedId = MINE_TO_DEPLETED.get(trackedMineId);
		if (depletedId == null)
		{
			return false;
		}
		WorldView wv = client.getTopLevelWorldView();
		if (wv == null || wv.getScene() == null)
		{
			return false;
		}
		Tile[][][] tiles = wv.getScene().getTiles();
		int plane = trackedLocation.getPlane();
		int sceneX = trackedLocation.getX() - wv.getBaseX();
		int sceneY = trackedLocation.getY() - wv.getBaseY();
		if (plane < 0 || plane >= tiles.length || sceneX < 0 || sceneX >= tiles[plane].length
			|| sceneY < 0 || sceneY >= tiles[plane][sceneX].length)
		{
			return false;
		}
		Tile tile = tiles[plane][sceneX][sceneY];
		if (tile == null || tile.getGameObjects() == null)
		{
			return false;
		}
		for (GameObject obj : tile.getGameObjects())
		{
			if (obj == null)
			{
				continue;
			}
			if (resolvedId(obj.getId()) == depletedId)
			{
				return true;
			}
		}
		return false;
	}

	/** The object's currently active composition id, resolving a varbit/varp-driven impostor swap if it has one. */
	private int resolvedId(int rawId)
	{
		ObjectComposition comp = client.getObjectDefinition(rawId);
		if (comp == null)
		{
			return rawId;
		}
		if (comp.getImpostorIds() != null)
		{
			ObjectComposition impostor = comp.getImpostor();
			if (impostor != null)
			{
				return impostor.getId();
			}
		}
		return comp.getId();
	}

	/**
	 * Clicking "Chip" auto-walks the player to the rock first, so they can be several tiles away
	 * for a few ticks right after the click. Distance alone can't mean "abandoned" until the
	 * player has actually arrived at least once; before that, only an implausibly long delay
	 * counts as giving up.
	 */
	private boolean abandoned()
	{
		if (client.getLocalPlayer() == null || trackedLocation == null)
		{
			return true;
		}
		int distance = client.getLocalPlayer().getWorldLocation().distanceTo(trackedLocation);
		if (distance <= ARRIVE_RADIUS)
		{
			hasArrived = true;
		}
		if (hasArrived)
		{
			return distance > DEPART_RADIUS;
		}
		return activationTicksElapsed > MAX_TRAVEL_TICKS;
	}

	private void wake()
	{
		state = State.AWAKE;
		ticksSinceNotMining = 0;
	}

	private void reset()
	{
		state = State.IDLE;
		trackedLocation = null;
		trackedMineId = null;
		estimateTicksTotal = 0;
		ticksElapsed = 0;
		activationTicksElapsed = 0;
		ticksSinceNotMining = 0;
		hasArrived = false;
		tickCyclePosition = 0;
		lastMiningXp = -1;
		ticksSinceMiningAnimation = ANIMATION_GRACE_TICKS + 1;
	}

	/**
	 * Typical (median) ticks to deplete at the local player's current real Mining level. See class
	 * comment for the per-action survival chance.
	 *
	 * This is a memoryless geometric distribution, which is heavily right-skewed: the mean (expected
	 * value) is pulled well above what you'll actually see most of the time, because a long tail of
	 * rare, very-long-lived rocks drags it up. The median -- the point half of all rocks deplete
	 * before -- is what "how long will this typically last" actually means, so that's what's shown
	 * here instead of the mean.
	 */
	private int estimateTicks()
	{
		int level = client.getRealSkillLevel(Skill.MINING);
		int clamped = Math.max(LEVEL_LOW, Math.min(LEVEL_HIGH, level));
		double frac = (double) (clamped - LEVEL_LOW) / (LEVEL_HIGH - LEVEL_LOW);
		double survival = SURVIVAL_LOW + frac * (SURVIVAL_HIGH - SURVIVAL_LOW);
		double clampedSurvival = Math.min(0.9999, Math.max(0.0001, survival));
		int medianActions = (int) Math.max(1, Math.ceil(Math.log(0.5) / Math.log(clampedSurvival)));
		return (int) Math.round(medianActions * ACTION_TICKS);
	}

	boolean overlayActive()
	{
		// Synced to the real mining animation, not to the click or to elapsed time -- clicking a
		// distant rock must not black out the screen while still walking over. The grace window
		// bridges the normal idle gap between swings (always at least ANIMATION_GRACE_TICKS so that
		// never flickers) but also honors Hide Delay: if the user has configured a longer grace
		// before hiding the overlay after they actually stop mining, that takes over once it's
		// larger than the baseline.
		double hideDelayTicks = config.hideDelay() / TICK_SECONDS;
		double graceTicks = Math.max(ANIMATION_GRACE_TICKS, hideDelayTicks);
		return config.enabled() && state == State.MINING
			&& ticksSinceMiningAnimation <= graceTicks
			&& activationTicksElapsed * TICK_SECONDS >= config.activationDelay();
	}

	int ticksRemaining()
	{
		return Math.max(0, estimateTicksTotal - ticksElapsed);
	}

	/** 0.0-1.0 fill fraction of the current gather cycle, for the tick-cycle pie. */
	double tickCycleFraction()
	{
		return Math.min(1.0, tickCyclePosition / ACTION_TICKS);
	}

	static double tickSeconds()
	{
		return TICK_SECONDS;
	}
}
