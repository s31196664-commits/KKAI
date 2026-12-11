package com.kkai.mobile;

import android.content.Context;
import android.text.Layout;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.EditText;

/** An editor with a visible overflow indicator and a drag gesture over the text itself. */
public final class ScrollEditor extends EditText {
    private final int slop, edge;
    private float startX,startY;
    private int startScroll;
    private boolean drag,thumb;
    public ScrollEditor(Context c,AttributeSet attrs){
        super(c,attrs);
        slop=ViewConfiguration.get(c).getScaledTouchSlop();
        edge=Math.round(c.getResources().getDisplayMetrics().density*14);
    }
    private int viewport(){return Math.max(0,getHeight()-getCompoundPaddingTop()-getCompoundPaddingBottom());}
    int overflow(){
        Layout content=getLayout();
        return content==null?0:Math.max(0,content.getHeight()-viewport());
    }
    private void grip(boolean active){if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(active);}
    private void thumbAt(float y,int limit){
        float position=(y-getCompoundPaddingTop())/Math.max(1f,viewport());
        scrollTo(getScrollX(),Math.round(limit*Math.max(0,Math.min(1f,position))));
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked(), limit=overflow();
        if(action==MotionEvent.ACTION_DOWN){
            startX=e.getX();startY=e.getY();startScroll=getScrollY();drag=false;
            thumb=limit>0&&isFocused()&&startX>=getWidth()-edge;
            if(limit>0)grip(true);
            if(thumb){thumbAt(e.getY(),limit);return true;}
        }
        if(action==MotionEvent.ACTION_MOVE&&limit>0){
            float dx=e.getX()-startX,dy=e.getY()-startY;
            if(thumb){thumbAt(e.getY(),limit);return true;}
            if(!drag&&Math.abs(dy)>slop&&Math.abs(dy)>Math.abs(dx)){
                if(hasSelection()&&(e.getEventTime()-e.getDownTime())>=ViewConfiguration.getLongPressTimeout())return super.onTouchEvent(e);
                drag=true;cancelLongPress();
                MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.onTouchEvent(cancel);cancel.recycle();
            }
            if(drag){
                int target=startScroll-Math.round(dy);
                scrollTo(getScrollX(),Math.max(0,Math.min(limit,target)));
                if(target<0||target>limit)grip(false);
                awakenScrollBars();
                return true;
            }
        }
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
            grip(false);
            if(drag||thumb){drag=thumb=false;return true;}
        }
        return super.onTouchEvent(e);
    }
}
