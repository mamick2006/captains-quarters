package cq.newgame;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.ModSpecAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.FactionSpecAPI;
import com.fs.starfarer.api.campaign.econ.SubmarketSpecAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI.ShipTypeHints;
import com.fs.starfarer.api.combat.ShipVariantAPI;

import cq.campaign.CqSettings;
import cq.newgame.pure.CqStartRules;

public final class CqFleetPool {

  private CqFleetPool() {
  }

  public static final class Entry {
    public final String hullId;
    public final String name;
    public final String designation;
    public final String size;
    public final int value;
    public final String source;
    public final String variantId;
    public final CqStartRules.Hull facts;

    Entry(String hullId, String name, String designation, String size, int value, String source,
        String variantId, CqStartRules.Hull facts) {
      this.hullId = hullId;
      this.name = name;
      this.designation = designation == null ? "" : designation;
      this.size = size;
      this.value = value;
      this.source = source;
      this.variantId = variantId;
      this.facts = facts;
    }
  }

  public static final String VANILLA_SOURCE = "Starsector";

  public static List<Entry> build() {
    return build(CqStartRules.Budgets.DEFAULTS);
  }

  public static List<Entry> build(CqStartRules.Budgets budgets) {
    List<Entry> out = new ArrayList<Entry>();
    Set<String> sold = CqStartRules.marketRule(soldHulls());
    if (sold == null) {
      Global.getLogger(CqFleetPool.class).warn("Captain's Quarters: the fleet builder found no ship"
          + " any market sells, so the lookup failed; it offers ships by its other rules alone");
    }
    lastSold = sold;
    lastSoldBuilt = true;
    for (ShipHullSpecAPI spec : Global.getSettings().getAllShipHullSpecs()) {
      try {
        CqStartRules.Hull facts = facts(spec, sold);
        if (!CqStartRules.fits(facts, CqStartRules.Flavour.LONE, false, budgets)
            && !CqStartRules.fits(facts, CqStartRules.Flavour.SMALL, false, budgets)) {
          continue;
        }
        String variant = variantFor(spec);
        if (variant == null) {
          continue;
        }
        out.add(new Entry(spec.getHullId(), spec.getHullName(), spec.getDesignation(), facts.size,
            facts.baseValue,
            source(spec), variant, facts));
      } catch (Throwable t) {
      }
    }
    Collections.sort(out, new Comparator<Entry>() {
      @Override
      public int compare(Entry a, Entry b) {
        if (a.value != b.value) {
          return a.value < b.value ? -1 : 1;
        }
        return a.name.compareToIgnoreCase(b.name);
      }
    });
    return out;
  }

  private static Set<String> lastSold;
  private static boolean lastSoldBuilt;

  private static final String BLACK_MARKET = "black_market";

  private static final String[] MARKET_ROLES = {
      "combatSmall", "combatMedium", "combatLarge", "combatCapital",
      "phaseSmall", "phaseMedium", "phaseLarge", "phaseCapital",
      "carrierSmall", "carrierMedium", "carrierLarge",
      "combatFreighterSmall", "combatFreighterMedium", "combatFreighterLarge",
      "freighterSmall", "freighterMedium", "freighterLarge",
      "tankerSmall", "tankerMedium", "tankerLarge",
      "personnelSmall", "personnelMedium", "personnelLarge",
      "linerSmall", "linerMedium", "linerLarge", "utility" };

  public static Set<String> notSellers() {
    return CqStartRules.notSellers(
        CqSettings.getStringList(CqStartRules.NOT_SELLERS_KEY, Collections.<String>emptyList()),
        Global.getSettings().getModManager().isModEnabled("nexerelin"));
  }

  static Set<String> sellers(Set<String> notSellers, List<String> failed) {
    List<String> shown = new ArrayList<String>();
    for (FactionSpecAPI f : Global.getSettings().getAllFactionSpecs()) {
      try {
        if (f != null && f.isShowInIntelTab()) {
          shown.add(f.getId());
        }
      } catch (Throwable t) {
        failed.add("faction " + idOf(f) + " (" + t + ")");
      }
    }
    String blackMarket = null;
    try {
      for (SubmarketSpecAPI s : Global.getSettings().getAllSubmarketSpecs()) {
        if (s != null && BLACK_MARKET.equals(s.getId())) {
          blackMarket = s.getFactionId();
        }
      }
    } catch (Throwable t) {
      failed.add("the black market's faction (" + t + ")");
    }
    return CqStartRules.sellers(shown, blackMarket, notSellers);
  }

  public static Set<String> soldHulls() {
    return soldHulls(notSellers());
  }

  public static Set<String> soldHulls(Set<String> notSellers) {
    Set<String> out = new HashSet<String>();
    List<String> failed = new ArrayList<String>();
    for (String id : sellers(notSellers, failed)) {
      Throwable first = null;
      try {
        FactionSpecAPI spec = Global.getSettings().getFactionSpec(id);
        if (spec == null) {
          continue;
        }
        Map<String, Float> sellFreq = spec.getShipSellFrequency();
        FactionAPI f = Global.getSettings().createBaseFaction(id);
        for (String role : MARKET_ROLES) {
          Set<String> variants;
          try {
            variants = f.getVariantsForRole(role);
          } catch (Throwable t) {
            first = first == null ? t : first;
            continue;
          }
          if (variants == null) {
            continue;
          }
          for (String v : variants) {
            try {
              if (v == null || v.endsWith("_wing")) {
                continue;
              }
              ShipHullSpecAPI k = Global.getSettings().getVariant(v).getHullSpec();
              if (k.hasTag("no_sell") || k.hasTag(CqStartRules.MILITARY_MARKET_ONLY)) {
                continue;
              }
              Float m = sellFreq == null ? null : sellFreq.get(k.getHullId());
              if (m != null && m.floatValue() <= 0f) {
                continue;
              }
              out.add(k.isDefaultDHull() && k.getDParentHullId() != null ? k.getDParentHullId()
                  : k.getHullId());
            } catch (Throwable t) {
              first = first == null ? t : first;
            }
          }
        }
      } catch (Throwable t) {
        first = first == null ? t : first;
      }
      if (first != null) {
        failed.add("faction " + id + " (" + first + ")");
      }
    }
    for (String line : failed) {
      Global.getLogger(CqFleetPool.class).warn("Captain's Quarters: the fleet builder could not read"
          + " which ships " + line + " sells; those ships may be missing from the picker");
    }
    return out;
  }

  private static String idOf(FactionSpecAPI f) {
    try {
      return f.getId();
    } catch (Throwable t) {
      return "?";
    }
  }

  public static CqStartRules.Hull facts(ShipHullSpecAPI spec) {
    if (!lastSoldBuilt) {
      lastSold = CqStartRules.marketRule(soldHulls());
      lastSoldBuilt = true;
    }
    return facts(spec, lastSold);
  }

  public static CqStartRules.Hull facts(ShipHullSpecAPI spec, Set<String> sold) {
    Set<String> hints = new HashSet<String>();
    for (ShipTypeHints h : spec.getHints()) {
      hints.add(h.name());
    }
    Set<String> baseTags = null;
    String baseId = spec.getBaseHullId();
    if (baseId != null && !baseId.equals(spec.getHullId())) {
      try {
        ShipHullSpecAPI base = Global.getSettings().getHullSpec(baseId);
        baseTags = base == null ? null : new HashSet<String>(base.getTags());
      } catch (Throwable missing) {
        baseTags = null;
      }
    }
    List<String> builtIns = spec.getBuiltInMods();
    return new CqStartRules.Hull(spec.getHullId(), spec.getHullSize().name(),
        Math.round(spec.getBaseValue()), new HashSet<String>(spec.getTags()), hints,
        builtIns == null ? null : new HashSet<String>(builtIns), spec.isDefaultDHull(), spec.isDHull(),
        baseTags, CqStartRules.soldAtMarket(spec.getHullId(), sold));
  }

  public static String source(ShipHullSpecAPI spec) {
    ModSpecAPI mod = spec.getSourceMod();
    return mod == null ? VANILLA_SOURCE : mod.getName();
  }

  public static String variantFor(ShipHullSpecAPI spec) {
    String hullId = spec.getHullId();
    String vanilla = CqStartRules.VANILLA_VARIANTS.get(hullId);
    if (vanilla != null && spec.getSourceMod() == null) {
      return vanilla;
    }
    String goal = null;
    String stock = null;
    List<String> ids = Global.getSettings().getHullIdToVariantListMap().getList(hullId);
    if (ids != null) {
      List<String> sorted = new ArrayList<String>(ids);
      Collections.sort(sorted);
      for (String id : sorted) {
        ShipVariantAPI v;
        try {
          v = Global.getSettings().getVariant(id);
        } catch (Throwable missing) {
          continue;
        }
        if (v == null || v.isEmptyHullVariant() || !hullId.equals(v.getHullSpec().getHullId())) {
          continue;
        }
        if (v.isGoalVariant() && goal == null) {
          goal = id;
        }
        if (stock == null) {
          stock = id;
        }
      }
    }
    if (goal != null) {
      return goal;
    }
    return stock;
  }
}
