package personal.needs;

public final class RecoveryStateTest {
    static void close(double actual, double expected) {
        if (Math.abs(actual-expected)>1e-8) throw new AssertionError(actual+" != "+expected);
    }
    public static void main(String[] args) {
        var s = new RecoveryState();
        s.sample(0, true, 1, 0.1, true, 0.2, 0.9, 0.9); s.commit(1,0.1);
        s.sample(10, true, 0.8, 0.2, true, 0.2, 0.9, 0.9);
        close(s.endurance(),0.98); close(s.fatigue(),0.11); s.commit(s.endurance(),s.fatigue());
        s.sample(20, false, 0.78, 0.21, true, 0.2, 0.9, 0.9);
        close(s.endurance(),0.96); close(s.fatigue(),0.12); s.commit(s.endurance(),s.fatigue());
        s.sample(2000, false, 0.76, 0.22, true, 0.2, 0.9, 0.9);
        close(s.endurance(),0.8); close(s.fatigue(),0.22); s.commit(s.endurance(),s.fatigue());
        s.sample(2010, true, 0.9, 0.05, true, 0.2, 0.9, 0.9);
        close(s.endurance(),0.9); close(s.fatigue(),0.05); s.commit(0.9,0.05);
        s.sample(2020, true, 0.7, 0.15, true, 0.2, 0, 0);
        close(s.endurance(),0.7); close(s.fatigue(),0.15); s.commit(0.7,0.15);
        s.sample(1, false, 0.2,0.8,true,0.2,0.9,0.9);
        close(s.endurance(),0.2); close(s.fatigue(),0.8);
        var other = new RecoveryState();
        other.sample(1,true,0.1,0.7,true,0.2,0.9,0.9);
        close(other.endurance(),0.1); close(other.fatigue(),0.7);
        System.out.println("RecoveryState: combat 0/90, grace, idle, restoration, clock reset and separate bodies passed");
    }
}
