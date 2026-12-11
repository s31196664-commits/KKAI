package com.kkai.mobile;
public final class MotionTest {
    public static void main(String[] a){
        check(Motion.lock(36,10,14)==Motion.HORIZONTAL);
        check(Motion.lock(8,30,14)==Motion.VERTICAL);
        check(Motion.lock(8,9,14)==Motion.WAIT);
        check(Motion.dest(1,35)==0 && Motion.dest(1,-45)==2 && Motion.dest(2,-20)==-1);
        check(Motion.commit(.39f,0,0,590));
        check(!Motion.commit(.60f,-800,30,590));
        check(Motion.commit(.12f,810,68,590));
        check(!Motion.commit(.12f,810,905,590));
        check(Motion.edge(400,400)>0 && Motion.edge(400,400)<100);
        check(Motion.duration(.10f,0)<Motion.duration(.90f,0));
        System.out.println("Motion: 10 checks passed");
    }
    private static void check(boolean condition){if(!condition)throw new AssertionError();}
}

