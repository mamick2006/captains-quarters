package cq.effects;

import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.econ.CommoditySpecAPI;

import cq.effects.pure.CqCargoRoom;

final class CqGive {

  private CqGive() {
  }

  static long commodity(CargoAPI cargo, CommoditySpecAPI spec, long units) {
    long fits = CqCargoRoom.fitCommodity(units, spec.isFuel(), spec.isPersonnel(), spec.isMeta(),
        spec.getCargoSpace(), room(cargo));
    if (fits > 0) {
      cargo.addCommodity(spec.getId(), fits);
    }
    return fits;
  }

  private static CqCargoRoom.Room room(CargoAPI cargo) {
    return new CqCargoRoom.Room(cargo.getSpaceLeft(), cargo.getMaxFuel() - cargo.getFuel(),
        cargo.getMaxPersonnel() - cargo.getTotalPersonnel());
  }
}
