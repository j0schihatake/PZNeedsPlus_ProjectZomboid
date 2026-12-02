package personal.needs;

public final class RopeProgressTest {
    private static void equal(int value,int expected) {
        if (value!=expected) throw new AssertionError(value+" != "+expected);
    }
    public static void main(String[] args) {
        var up=new RopeProgress(2,0);
        equal(up.update(10,false,true,true,false,0.2),RopeProgress.RUNNING);
        equal(up.update(1000,false,false,false,false,2),RopeProgress.RUNNING);
        equal(up.update(1100,false,true,true,true,2),RopeProgress.RUNNING);
        equal(up.update(1200,false,false,false,true,2),RopeProgress.DONE);
        var down=new RopeProgress(0,0);
        equal(down.update(10,false,true,true,false,2),RopeProgress.RUNNING);
        equal(down.update(1000,false,false,false,true,0),RopeProgress.DONE);
        var cancelled=new RopeProgress(0,0);cancelled.cancel();
        equal(cancelled.update(10,false,true,true,false,1),RopeProgress.RUNNING);
        equal(cancelled.update(1000,false,false,false,true,0),RopeProgress.FAILED);
        var timeout=new RopeProgress(1,0);
        equal(timeout.update(61000,false,true,true,false,0.5),RopeProgress.RUNNING);
        equal(timeout.update(62000,false,false,false,true,0),RopeProgress.FAILED);
        equal(new RopeProgress(1,0).update(2000,false,false,false,true,0),RopeProgress.FAILED);
        equal(new RopeProgress(1,0).update(0,true,false,false,true,0),RopeProgress.FAILED);
        System.out.println("RopeProgress: bidirectional landings, window hold, cancellation, timeout and death passed");
    }
}
