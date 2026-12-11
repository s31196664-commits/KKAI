package com.kkai.mobile;

/** Device-independent decisions for the home pager. Distances here are in pixels. */
final class Motion {
    static final int WAIT=0, HORIZONTAL=1, VERTICAL=2;

    private Motion(){}

    static int lock(float dx,float dy,int slop){
        float x=Math.abs(dx), y=Math.abs(dy);
        if(x>slop && x>y*1.35f)return HORIZONTAL;
        return y>slop ? VERTICAL : WAIT;
    }

    static int dest(int current,float dx){
        if(dx==0)return -1;
        int next=current+(dx<0?1:-1);
        return next>=0&&next<3?next:-1;
    }

    static boolean commit(float fraction,float forwardVelocity,float acrossVelocity,float minVelocity){
        // A decisive reverse flick is intentional even after a long drag.
        if(forwardVelocity<-minVelocity && -forwardVelocity>Math.abs(acrossVelocity)*1.2f)return false;
        return fraction>=.38f || (fraction>=.085f && forwardVelocity>minVelocity &&
            forwardVelocity>Math.abs(acrossVelocity)*1.25f);
    }

    static float edge(float distance,float width){
        return distance*.34f/(1+Math.abs(distance)/Math.max(1,width*.48f));
    }

    static long duration(float fraction,float widthsPerSecond){
        float base=120+160*(float)Math.sqrt(Math.max(0,Math.min(1,fraction)));
        return Math.round(Math.max(105,base-25*Math.min(3,Math.max(0,widthsPerSecond))));
    }
}
