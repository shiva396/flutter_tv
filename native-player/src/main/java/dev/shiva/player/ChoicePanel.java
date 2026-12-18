package dev.shiva.player;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.List;
import java.util.function.IntConsumer;

/** Focusable TV menu. Android routes Back to this window before the activity. */
final class ChoicePanel {
    private ChoicePanel() {}

    static PopupWindow show(View anchor,boolean above,String title,List<String> items,
                            int active,IntConsumer choose,Runnable dismissed) {
        Context context=anchor.getContext();
        float scale=PlayerActivity.uiScale(context);
        int unit=Math.round(48*scale), pad=Math.round(10*scale);
        int width=Math.round((above?388:284)*scale);
        int height=unit*(Math.min(items.size(),above?6:8)+1)+2*pad;
        LinearLayout box=new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad,pad,pad,pad);
        GradientDrawable panel=new GradientDrawable();
        panel.setColor(0xff10141e);
        panel.setStroke(Math.max(1,Math.round(scale)),0xff414857);
        panel.setCornerRadius(2*pad);
        TextView header=new TextView(context);
        header.setText(title);
        header.setTextColor(0xffbdc5d6);
        header.setTextSize(TypedValue.COMPLEX_UNIT_PX,16*scale);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(pad,0,pad,0);
        box.addView(header,-1,unit);
        ListView list=new ListView(context);
        list.setDivider(null);
        list.setVerticalScrollBarEnabled(true);
        GradientDrawable highlight=new GradientDrawable();
        highlight.setColor(0xfff6f7fa);
        highlight.setCornerRadius(pad);
        list.setSelector(highlight);
        list.setAdapter(new ArrayAdapter<String>(context,android.R.layout.simple_list_item_1,items){
            @Override public View getView(int i,View old,ViewGroup parent) {
                TextView label=old==null?new TextView(context):(TextView)old;
                label.setLayoutParams(new AbsListView.LayoutParams(-1,unit));
                label.setGravity(Gravity.CENTER_VERTICAL);
                label.setPadding(pad,0,pad,0);
                label.setSingleLine();
                label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                label.setTextSize(TypedValue.COMPLEX_UNIT_PX,18*scale);
                label.setText((i==active?"✓   ":"")+items.get(i));
                label.setTextColor(new android.content.res.ColorStateList(
                    new int[][]{{android.R.attr.state_selected},{}},
                    new int[]{Color.BLACK,i==active?0xffff6980:Color.WHITE}));
                return label;
            }
        });
        box.addView(list,-1,height-unit-2*pad);
        PopupWindow window=new PopupWindow(box,width,height,true);
        window.setBackgroundDrawable(panel);
        window.setOutsideTouchable(true);
        window.setElevation(6*scale);
        window.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        window.setOnDismissListener(()->{
            if(anchor.isAttachedToWindow())anchor.requestFocus();
            dismissed.run();
        });
        list.setOnItemClickListener((parent,v,i,id)->{
            window.dismiss();
            choose.accept(i);
        });
        list.setOnKeyListener((v,key,e)->{
            if(key!=KeyEvent.KEYCODE_DPAD_LEFT && key!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
            if(e.getAction()==KeyEvent.ACTION_DOWN)window.dismiss();
            return true;
        });
        window.showAsDropDown(anchor,0,above?-anchor.getHeight()-height-pad:pad,Gravity.END);
        list.requestFocus();
        list.setSelection(Math.max(0,active));
        return window;
    }
}
