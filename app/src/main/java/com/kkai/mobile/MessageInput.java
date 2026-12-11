package com.kkai.mobile;

import android.content.Context;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;

/** Keeps multiline composition and exposes the selected send action to Android IMEs. */
final class MessageInput extends EditText {
    private final boolean explicitButton;
    MessageInput(Context c,boolean explicitButton){super(c);this.explicitButton=explicitButton;}
    void configure(Runnable onSend){
        setImeOptions(actionOptions(getImeOptions()));
        setOnEditorActionListener((view,action,event)->{
            if(explicitButton)return false;
            if(event!=null){
                if(event.getKeyCode()!=KeyEvent.KEYCODE_ENTER&&event.getKeyCode()!=KeyEvent.KEYCODE_NUMPAD_ENTER)return false;
                if(event.isShiftPressed()||(!event.hasNoModifiers()))return false;
                if(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled())onSend.run();
                return true;
            }
            if(action!=EditorInfo.IME_ACTION_SEND)return false;
            onSend.run();return true;
        });
    }
    private int actionOptions(int original){
        return (original&~(EditorInfo.IME_MASK_ACTION|EditorInfo.IME_FLAG_NO_ENTER_ACTION))|EditorInfo.IME_FLAG_NO_EXTRACT_UI|
            (explicitButton?EditorInfo.IME_ACTION_NONE|EditorInfo.IME_FLAG_NO_ENTER_ACTION:EditorInfo.IME_ACTION_SEND);
    }
    @Override public InputConnection onCreateInputConnection(EditorInfo out){
        InputConnection connection=super.onCreateInputConnection(out);
        if(connection!=null)out.imeOptions=actionOptions(out.imeOptions);
        return connection;
    }
}
