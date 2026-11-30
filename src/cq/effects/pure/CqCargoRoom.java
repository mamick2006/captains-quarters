package cq.effects.pure;

public final class CqCargoRoom {

  private static final double SLACK = 1e-4;

  public static final class Room {
    public final double hold;
    public final double fuel;
    public final double berths;

    public Room(double hold, double fuel, double berths) {
      this.hold = hold;
      this.fuel = fuel;
      this.berths = berths;
    }
  }

  private CqCargoRoom() {
  }

  public static long fit(long want, double room, double perUnit) {
    if (want <= 0) {
      return 0;
    }
    if (perUnit <= 0) {
      return want;
    }
    if (room <= 0) {
      return 0;
    }
    long fits = (long) Math.floor(room / perUnit + SLACK);
    return Math.min(want, fits);
  }

  public static long fitCommodity(long want, boolean fuel, boolean personnel, boolean meta,
      double perUnit, Room room) {
    if (meta) {
      return Math.max(0, want);
    }
    if (fuel) {
      return fit(want, room.fuel, 1);
    }
    if (personnel) {
      return fit(want, room.berths, 1);
    }
    return fit(want, room.hold, perUnit);
  }
}
