package app.nekodrama;

import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.ArrayList;

public class MainActivity extends Activity {
    static final int BG=0xff10101b, CARD=0xff232335, PEACH=0xffff9986, MUTED=0xffc0bfd5;
    final ArrayList<Entry> library=new ArrayList<>();
    SharedPreferences prefs;
    LinearLayout body;
    VideoView video;
    MediaController controls;
    Entry current;
    int section;
    String query="";
    boolean tv, prepared, playing;

    public void onCreate(Bundle state) {
        super.onCreate(state);
        tv=(getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)==Configuration.UI_MODE_TYPE_TELEVISION;
        prefs=getSharedPreferences("library",MODE_PRIVATE);
        String base="https://media.w3.org/2010/05/";
        library.add(new Entry("Big Buck Bunny · Trailer",base+"bunny/trailer.mp4"));
        library.add(new Entry("Sintel · Trailer",base+"sintel/trailer.mp4"));
        library.add(new Entry("Angel One · HLS demo","https://storage.googleapis.com/shaka-demo-assets/angel-one-hls/hls.m3u8"));
        try {
            JSONArray list=new JSONArray(prefs.getString("custom","[]"));
            for(int i=0;i<list.length();i++) {
                JSONArray item=list.getJSONArray(i);
                library.add(new Entry(item.getString(0),item.getString(1)));
            }
        } catch(JSONException | IllegalArgumentException ex) {
            Toast.makeText(this,"Could not load some streams",Toast.LENGTH_LONG).show();
        }
        home();
    }

    int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    GradientDrawable box(int color) {
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(14));
        return g;
    }
    LinearLayout column() {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    TextView label(LinearLayout parent,String value,int size,int color) {
        TextView t=new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0,dp(5),0,dp(5));
        if(size>=18) t.setTypeface(Typeface.DEFAULT_BOLD);
        parent.addView(t);
        return t;
    }
    void action(View v, Runnable task) {
        v.setFocusable(true);
        v.setOnClickListener(x->task.run());
        v.setOnFocusChangeListener((x,focus)->{
            GradientDrawable g=(GradientDrawable)x.getBackground();
            g.setStroke(dp(3),focus?Color.WHITE:Color.TRANSPARENT);
        });
    }
    TextView button(LinearLayout parent,String title,boolean primary,Runnable task) {
        TextView b=label(parent,title,15,primary?BG:Color.WHITE);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(box(primary?PEACH:CARD));
        b.setPadding(dp(12),dp(10),dp(12),dp(10));
        b.setMinHeight(dp(50));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        if(parent.getOrientation()==LinearLayout.HORIZONTAL) {
            p.width=0;
            p.weight=1;
            p.rightMargin=dp(5);
        }
        p.topMargin=dp(8);
        b.setLayoutParams(p);
        action(b,task);
        return b;
    }
    void page() {
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFitsSystemWindows(true);
        body=column();
        int pad=dp(tv?44:18);
        body.setPadding(pad,dp(tv?26:16),pad,dp(48));
        scroll.addView(body);
        setContentView(scroll);
        label(body,"▶   NekoDrama",24,PEACH);
    }
    int position(Entry e) { return prefs.getInt("time"+e.url,0); }
    boolean saved(Entry e) { return prefs.getBoolean("saved"+e.url,false); }
    String time(Entry e) {
        int s=position(e)/1000;
        return (s/60)+":"+(s%60<10?"0":"")+s%60;
    }
    void home() {
        page();
        label(body,"Asian dramas, without the drama.",15,MUTED);
        LinearLayout tabs=new LinearLayout(this);
        body.addView(tabs);
        String[] names={"Home","Saved","Search"};
        for(int i=0;i<3;i++) {
            final int index=i;
            TextView tab=button(tabs,names[i],section==i,()->{
                if(index==2) dialog(true);
                else { section=index; home(); }
            });
            if(section==i && tv) tab.requestFocus();
        }
        if(section==0) {
            button(body,"＋   Add a stream",false,()->dialog(false));
            for(Entry e:library) if(e.url.equals(prefs.getString("last","")) && position(e)>0)
                button(body,"▶   Resume "+e.title+"   ·   "+time(e),true,()->play(e));
        }
        label(body,section==0?"Your streams":section==1?"Saved titles":"Results for “"+query+"”",21,Color.WHITE)
            .setPadding(0,dp(24),0,dp(8));
        int count=0;
        for(int i=library.size()-1;i>=0;i--) {
            if(i==2 && section==0) {
                if(count==0) label(body,"Add a direct HTTPS video link to start your library.",15,MUTED);
                label(body,"Sample videos",21,Color.WHITE).setPadding(0,dp(22),0,dp(8));
            }
            Entry e=library.get(i);
            if(section==1 && !saved(e) || section==2 && !e.matches(query)) continue;
            count++;
            LinearLayout card=column();
            card.setBackground(box(CARD));
            card.setPadding(dp(18),dp(13),dp(18),dp(13));
            label(card,(i<3?"SAMPLE":"MY STREAM")+(saved(e)?"    ★":"")+
                (position(e)>0?"    •    "+time(e):""),12,PEACH);
            label(card,e.title,21,Color.WHITE);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
            p.bottomMargin=dp(10);
            body.addView(card,p);
            action(card,()->details(e));
        }
        if(count==0) label(body,section==1?"Open a title and choose Save.":"No matching titles.",16,MUTED);
    }
    void details(Entry e) {
        page();
        button(body,"‹   Back",false,this::home);
        label(body,e.title,30,Color.WHITE).setPadding(0,dp(36),0,dp(8));
        label(body,Uri.parse(e.url).getHost(),16,MUTED);
        TextView start=button(body,position(e)>0?"▶   Resume at "+time(e):"▶   Play",true,()->play(e));
        if(tv) start.requestFocus();
        if(position(e)>0) button(body,"Play from beginning",false,()->{
            prefs.edit().remove("time"+e.url).apply();
            play(e);
        });
        button(body,saved(e)?"★   Remove from saved":"☆   Save",false,()->{
            prefs.edit().putBoolean("saved"+e.url,!saved(e)).apply();
            details(e);
        });
        if(library.indexOf(e)>=3) button(body,"Delete stream",false,()->
            new AlertDialog.Builder(this).setMessage("Delete this stream from this device?")
                .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
                    library.remove(e);
                    prefs.edit().remove("saved"+e.url).remove("time"+e.url).apply();
                    persist();
                    home();
                }).show());
        body.setTag(e);
    }
    void persist() {
        JSONArray list=new JSONArray();
        for(int i=3;i<library.size();i++) {
            Entry e=library.get(i);
            list.put(new JSONArray().put(e.title).put(e.url));
        }
        prefs.edit().putString("custom",list.toString()).apply();
    }
    void dialog(boolean search) {
        LinearLayout form=column();
        form.setPadding(dp(20),dp(10),dp(20),0);
        EditText name=new EditText(this), link=new EditText(this);
        name.setHint("Title");
        name.setSingleLine();
        form.addView(name);
        if(!search) {
            link.setHint("https://…  MP4 or HLS");
            link.setSingleLine();
            link.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
            form.addView(link);
        } else name.setText(query);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(search?"Search library":"Add a direct video")
            .setView(form).setPositiveButton(search?"Search":"Add",null).setNegativeButton("Cancel",null).show();
        d.getButton(-1).setOnClickListener(v->{
            String title=name.getText().toString().trim();
            if(search) { section=2; query=title; }
            else {
                if(title.isEmpty()) { name.setError("Enter a title"); return; }
                try {
                    Entry item=new Entry(title,link.getText().toString());
                    for(Entry e:library) if(item.url.equals(e.url)) {
                        link.setError("Already in library"); return;
                    }
                    library.add(item);
                    persist();
                    section=0;
                } catch(IllegalArgumentException ex) { link.setError("Enter a direct HTTPS link"); return; }
            }
            d.dismiss();
            home();
        });
    }
    void play(Entry e) {
        current=e;
        prepared=false;
        playing=true;
        FrameLayout frame=new FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);
        VideoView player=new VideoView(this);
        video=player;
        frame.addView(player,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        ProgressBar loading=new ProgressBar(this);
        frame.addView(loading,new FrameLayout.LayoutParams(dp(50),dp(50),Gravity.CENTER));
        setContentView(frame);
        controls=new MediaController(this);
        player.setMediaController(controls);
        player.setOnPreparedListener(mp->{
            if(video!=player) return;
            prepared=true;
            loading.setVisibility(View.GONE);
            if(position(e)>0) player.seekTo(position(e));
            if(playing) player.start();
        });
        player.setOnCompletionListener(mp->{
            if(video!=player) return;
            prepared=false;
            prefs.edit().remove("time"+e.url).apply();
            leavePlayer();
        });
        player.setOnErrorListener((mp,what,extra)->{
            if(video==player) {
                leavePlayer();
                new AlertDialog.Builder(this).setMessage("Unable to play this stream. Check the network, direct link and device format support.")
                    .setPositiveButton("Retry",(d,w)->play(e)).setNegativeButton("Close",null).show();
            }
            return true;
        });
        player.setVideoURI(Uri.parse(e.url));
        player.requestFocus();
    }
    void checkpoint() {
        if(video!=null && prepared) {
            int pos=Entry.resume(video.getCurrentPosition(),video.getDuration());
            prefs.edit().putInt("time"+current.url,pos).putString("last",current.url).apply();
        }
    }
    void leavePlayer() {
        checkpoint();
        controls.hide();
        VideoView old=video;
        video=null;
        old.stopPlayback();
        details(current);
    }
    public boolean onKeyDown(int key, KeyEvent event) {
        if(video!=null && prepared) {
            switch(key) {
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if(video.isPlaying()) video.pause(); else video.start();
                    controls.show();
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    video.seekTo(Math.max(0,video.getCurrentPosition()+
                        (key==KeyEvent.KEYCODE_DPAD_LEFT?-10000:10000)));
                    controls.show();
                    return true;
            }
        }
        return super.onKeyDown(key,event);
    }
    public void onBackPressed() {
        if(video!=null) leavePlayer();
        else if(body.getTag()!=null) home();
        else if(section!=0) { section=0; home(); }
        else super.onBackPressed();
    }
    protected void onPause() {
        checkpoint();
        if(video!=null) {
            playing=false;
            video.pause();
        }
        super.onPause();
    }
    protected void onDestroy() {
        if(video!=null) video.stopPlayback();
        super.onDestroy();
    }
}
