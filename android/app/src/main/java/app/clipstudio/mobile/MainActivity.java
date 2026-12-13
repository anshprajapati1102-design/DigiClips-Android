package app.clipstudio.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import androidx.media3.effect.BitmapOverlay;
import androidx.media3.effect.OverlayEffect;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.core.content.FileProvider;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.*;
import java.util.*;

@UnstableApi
public final class MainActivity extends Activity {
    private static final int PURPLE=0xff6C4CF1, INK=0xff1B1B33, MUTED=0xff6E6E86, BG=0xffF5F4FA,
        CARD=0xffffffff, LINE=0xffE7E6F0, LAV=0xffEFEBFF, CREAM=0xffFDF6E9, ORANGE=0xffB47512, RED=0xffE4443F;
    private LinearLayout root, body;
    private TextView status;
    private Uri source;
    private String title="Selected video";
    private Vault vault;
    private Transformer transformer;
    private java.io.File activeOutput;
    private String hookText = "";
    private int pendingCount, clipIndex, requestedSeconds;
    private long sourceDuration;
    private String batchId, batchTitle;
    private Uri batchSource;
    private Bitmap hookBitmap;
    private boolean watermarkOn;
    private String watermarkText = "";
    private String watermarkLogo;
    private boolean movingWatermark, hookMiddle, watermarkRemoved, adPlaying, adsRemoved;
    private int watermarkPlacement;
    private Runnable adReward;
    private Draft.Job draft;
    private SpeechModels.Spec selectedModel;
    private int selectedStyle;
    private boolean captionsEnabled;
    private Thread transcriptionThread;
    private int exportGeneration;
    private boolean liveMode, autoHighlights, romanizeHindi, blurBackground = true, fillFrame, onlyStrong;
    private int captionOffsetMs, outputHeight = 1920, chosenLength = 20, chosenCount = 1;
    private List<Highlight.Pick> picks = Collections.emptyList();
    private String downloadProcess;
    private java.io.File importedVideo;
    private LiveMonitor monitor;
    private final ArrayDeque<LiveMonitor.Spike> liveQueue=new ArrayDeque<>();
    private boolean liveCutting, liveStopped;
    private int liveClips, liveFailed;
    private long liveClipMs;
    private String liveBatch, liveTitle;
    private Bitmap liveHook;
    private MiniGame activeGame;
    private java.io.File liveFolder;
    private final StringBuilder liveLogText=new StringBuilder();
    private TextView liveInfo, liveLog, liveCount;
    private Button liveButton;
    private Runnable batchDone;
    private java.util.function.Consumer<String> batchFailed;
    private volatile Process liveCutProcess;
    private String liveEndReason;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);vault=new Vault(this);
        android.content.SharedPreferences settings=getSharedPreferences("settings",MODE_PRIVATE);
        watermarkOn=settings.getBoolean("watermark",false);watermarkText=settings.getString("watermarkText","");watermarkLogo=settings.getString("watermarkLogo",null);movingWatermark=settings.getBoolean("movingWatermark",false);hookMiddle=settings.getBoolean("hookMiddle",false);watermarkPlacement=settings.getInt("watermarkPlacement",3);
        draft=Draft.load(draftFile());
        home();
    }
    private int dp(int n) { return (int)(n*getResources().getDisplayMetrics().density+.5f); }
    private TextView text(String s,int size,int color,boolean bold) { TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));return t; }
    private android.graphics.drawable.GradientDrawable rounded(int color,int stroke,int radius) { var d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d; }
    private android.graphics.drawable.GradientDrawable background(int color,int stroke) { return rounded(color,stroke,16); }
    private void padding(View v,int n) {v.setPadding(dp(n),dp(n),dp(n),dp(n));}
    private LinearLayout row() {LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private LinearLayout column() {LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private void gap(LinearLayout v,int h) { View g=new View(this);v.addView(g,new LinearLayout.LayoutParams(1,dp(h))); }
    private void gapX(LinearLayout v,int w) { View g=new View(this);v.addView(g,new LinearLayout.LayoutParams(dp(w),1)); }
    private Button button(String s,Runnable action) {
        Button b=new Button(this);b.setText(s);b.setTextColor(Color.WHITE);b.setAllCaps(false);b.setTextSize(15);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setBackground(rounded(PURPLE,0,14));
        b.setPadding(dp(16),0,dp(16),0);b.setMinHeight(dp(48));b.setMinWidth(0);b.setStateListAnimator(null);
        b.setOnClickListener(v->action.run());return b;
    }
    private TextView softButton(String s,Runnable action) {
        TextView b=text(s,13,PURPLE,true);b.setGravity(Gravity.CENTER);b.setBackground(rounded(LAV,0,12));b.setMaxLines(1);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setPadding(dp(10),dp(11),dp(10),dp(11));b.setClickable(true);b.setOnClickListener(v->action.run());return b;
    }
    private TextView iconButton(String glyph,int color,Runnable action) {
        TextView b=text(glyph,17,color,false);b.setGravity(Gravity.CENTER);b.setLayoutParams(new LinearLayout.LayoutParams(dp(38),dp(38)));
        b.setBackground(rounded(LAV,0,11));b.setClickable(true);b.setOnClickListener(v->action.run());return b;
    }
    private TextView badge(String s,int fill,int color) {
        TextView b=text(s,11,color,true);b.setGravity(Gravity.CENTER);b.setBackground(rounded(fill,0,8));b.setPadding(dp(8),dp(4),dp(8),dp(4));return b;
    }
    private TextView chip(String glyph) {
        TextView v=text(glyph,15,PURPLE,true);v.setGravity(Gravity.CENTER);v.setLayoutParams(new LinearLayout.LayoutParams(dp(34),dp(34)));
        v.setBackground(rounded(LAV,0,10));return v;
    }
    private Switch pill(Switch s) {
        s.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        s.setTrackTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{PURPLE,0xffDAD8E8}));
        s.setShowText(false);
        return s;
    }
    private LinearLayout card() {LinearLayout c=column();c.setBackground(rounded(CARD,LINE,18));padding(c,16);return c;}
    private LinearLayout cardWithTitle(String glyph,String titleText,String subtitle) {
        LinearLayout c=card();LinearLayout top=row();top.addView(chip(glyph));
        LinearLayout titles=column();LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=dp(12);
        titles.addView(text(titleText,16,INK,true));
        if(subtitle!=null&&!subtitle.isEmpty()){gap(titles,2);titles.addView(text(subtitle,12,MUTED,false));}
        top.addView(titles,p);c.addView(top);gap(c,12);
        return c;
    }
    private LinearLayout switchRow(String titleText,String subtitle,Switch s) {
        LinearLayout r=row();LinearLayout t=column();t.addView(text(titleText,15,INK,true));
        if(subtitle!=null&&!subtitle.isEmpty()){gap(t,2);t.addView(text(subtitle,12,MUTED,false));}
        r.addView(t,new LinearLayout.LayoutParams(0,-2,1));r.addView(pill(s));
        return r;
    }
    private EditText field(String hint,String value) {
        EditText f=new EditText(this);f.setSingleLine(true);f.setHint(hint);f.setText(value);
        f.setTextSize(14);f.setTextColor(INK);f.setHintTextColor(MUTED);
        f.setBackground(rounded(0xffF8F7FF,0xffD7D2F2,12));f.setPadding(dp(12),dp(10),dp(12),dp(10));
        return f;
    }
    private LinearLayout appHeader() {
        LinearLayout bar=row();bar.setBackgroundColor(Color.WHITE);bar.setPadding(dp(16),dp(12),dp(16),dp(12));
        TextView logo=text("▶",17,Color.WHITE,true);logo.setGravity(Gravity.CENTER);logo.setBackground(rounded(RED,0,11));
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(36),dp(36)));bar.addView(logo);
        LinearLayout titles=column();titles.addView(text("DIGICLIPS",20,INK,true));titles.addView(text("BY DIGIRG",9,RED,true));
        LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,-2,1);tp.leftMargin=dp(10);bar.addView(titles,tp);
        TextView pro=text("GO PRO",11,ORANGE,true);pro.setGravity(Gravity.CENTER);pro.setBackground(rounded(CREAM,0,9));
        pro.setPadding(dp(10),dp(7),dp(10),dp(7));pro.setClickable(true);
        pro.setOnClickListener(v->message("DigiClips Pro isn't part of this build: every feature here is free and runs on the device."));
        bar.addView(pro);
        return bar;
    }
    private LinearLayout segmented() {
        LinearLayout box=row();box.setBackground(rounded(0xffF1F0F7,0,14));box.setPadding(dp(4),dp(4),dp(4),dp(4));
        box.addView(tab("▶   Normal Video",!liveMode,()->{liveMode=false;home();}),new LinearLayout.LayoutParams(0,dp(42),1));
        box.addView(tab("◉   Live Stream",liveMode,()->{liveMode=true;home();}),new LinearLayout.LayoutParams(0,dp(42),1));
        return box;
    }
    private TextView tab(String label,boolean active,Runnable action) {
        TextView t=text(label,14,active?INK:MUTED,active);t.setGravity(Gravity.CENTER);
        t.setBackground(active?rounded(Color.WHITE,LINE,11):rounded(Color.TRANSPARENT,0,11));
        t.setClickable(true);t.setOnClickListener(v->action.run());return t;
    }
    private void base(String heading,boolean back) {
        root=column();root.setBackgroundColor(BG);setContentView(root);
        if(heading!=null){
            LinearLayout bar=row();bar.setBackgroundColor(Color.WHITE);bar.setPadding(dp(16),dp(14),dp(16),dp(14));
            if(back){TextView b=text("←",22,PURPLE,false);b.setPadding(0,0,dp(10),0);b.setClickable(true);b.setOnClickListener(v->home());bar.addView(b);}
            bar.addView(text(heading,19,INK,true),new LinearLayout.LayoutParams(0,-2,1));
            root.addView(bar);
            View line=new View(this);line.setBackgroundColor(LINE);root.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        }
        ScrollView scroll=new ScrollView(this);scroll.setClipToPadding(false);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=column();body.setPadding(dp(16),dp(16),dp(16),dp(30));scroll.addView(body);
        LinearLayout banner=banner();if(banner!=null)root.addView(banner);
    }
    /** A stand-in banner: the build includes no ad network, and a rewarded ad hides it for the session. */
    private LinearLayout banner(){
        if(adsRemoved)return null;
        LinearLayout bar=row();bar.setBackground(rounded(CREAM,0xffF0DFC0,0));bar.setPadding(dp(12),dp(8),dp(12),dp(8));
        bar.addView(badge("AD",Color.WHITE,ORANGE));gapX(bar,8);
        LinearLayout texts=column();
        texts.addView(text("Sponsored banner",12,INK,true));
        texts.addView(text("Placeholder: no ad network is included.",10,MUTED,false));
        bar.addView(texts,new LinearLayout.LayoutParams(0,-2,1));
        TextView remove=softButton("Remove ads",()->adScreen(()->{adsRemoved=true;home();}));
        remove.setTextSize(11);
        bar.addView(remove);
        return bar;
    }
    private LinearLayout styleTiles(Spinner style) {
        LinearLayout box=row();
        String[] labels={"VIRAL","NEON","BOLD","CLEAN"};
        int[] colors={0xffF6CF4A,0xff66E3E8,0xffFFFFFF,0xffC9D1E3};
        int count=CaptionOverlay.STYLES.length;
        for(int i=0;i<count;i++){
            final int index=i;
            LinearLayout tile=column();tile.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(84),1);if(i<count-1)p.rightMargin=dp(8);tile.setLayoutParams(p);
            TextView label=text(labels[Math.min(i,labels.length-1)],10,colors[Math.min(i,colors.length-1)],true);label.setGravity(Gravity.CENTER);
            label.setBackground(rounded(0xff22223A,0,7));label.setPadding(dp(6),dp(4),dp(6),dp(4));tile.addView(label);
            gap(tile,8);
            TextView name=text(CaptionOverlay.STYLES[i],11,MUTED,false);name.setGravity(Gravity.CENTER);tile.addView(name);
            tile.setClickable(true);
            tile.setOnClickListener(v->{style.setSelection(index);paintTiles((LinearLayout)v.getParent(),style);});
            box.addView(tile);
        }
        paintTiles(box,style);
        return box;
    }
    private void paintTiles(LinearLayout box,Spinner style) {
        for(int i=0;i<box.getChildCount();i++){
            View child=box.getChildAt(i);
            if(!(child instanceof LinearLayout))continue;
            boolean active=i==style.getSelectedItemPosition();
            child.setBackground(rounded(active?LAV:Color.WHITE,active?PURPLE:LINE,14));
        }
    }
    /** A row of selectable pills, like the iOS app's option pills. */
    private LinearLayout choices(String[] values,int selected,java.util.function.IntConsumer pick) {
        LinearLayout box=row();
        for(int i=0;i<values.length;i++){
            final int index=i;
            TextView chip=text(values[i],12,index==selected?Color.WHITE:INK,true);
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(rounded(index==selected?PURPLE:LAV,0,10));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(34),1);
            if(i<values.length-1)p.rightMargin=dp(6);
            chip.setClickable(true);
            chip.setOnClickListener(v->{
                pick.accept(index);
                for(int j=0;j<box.getChildCount();j++){
                    TextView other=(TextView)box.getChildAt(j);
                    boolean active=j==index;
                    other.setTextColor(active?Color.WHITE:INK);
                    other.setBackground(rounded(active?PURPLE:LAV,0,10));
                }
            });
            box.addView(chip,p);
        }
        return box;
    }
    private void home() {
        adPlaying=false;
        if(activeGame!=null){activeGame.stop();activeGame=null;}
        if(monitor!=null){liveScreen();return;}
        base(null,false);root.addView(appHeader(),0);
        View topLine=new View(this);topLine.setBackgroundColor(LINE);root.addView(topLine,1,new LinearLayout.LayoutParams(-1,dp(1)));
        body.addView(segmented());gap(body,16);
        if(!liveMode&&draft!=null){LinearLayout resume=card();LinearLayout head=row();
            head.addView(text("Unfinished clip job",15,INK,true),new LinearLayout.LayoutParams(0,-2,1));head.addView(badge("SAVED",LAV,PURPLE));resume.addView(head);gap(resume,8);
            resume.addView(text(draft.title()+" • "+(draft.total()-draft.next())+" of "+draft.total()+" clip(s) left",12,MUTED,false));gap(resume,12);
            LinearLayout resumeRow=row();
            resumeRow.addView(softButton("Resume clips",this::resumeDraft),new LinearLayout.LayoutParams(0,dp(44),1));gapX(resumeRow,8);
            resumeRow.addView(softButton("Discard",()->new AlertDialog.Builder(this).setMessage("Delete the saved job? Clips already exported stay in the vault.").setNegativeButton("Cancel",null).setPositiveButton("Discard",(d,w)->{Draft.clear(draftFile());draft=null;home();}).show()),new LinearLayout.LayoutParams(0,dp(44),1));
            resume.addView(resumeRow);body.addView(resume);gap(body,14);}
        body.addView(text(liveMode?"Clip a Twitch or YouTube live stream automatically when its chat spikes.":"Turn long videos into vertical clips.",13,MUTED,false));gap(body,14);
        LinearLayout input=cardWithTitle(liveMode?"◉":"▦",liveMode?"Live stream":"Video source",liveMode?"Chat spikes mark the moments":"A file from your device, or a link");gap(input,10);
        EditText url=field(liveMode?"Paste a live-stream link":"Paste a video link","");url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        if(liveMode){
            url.setHint("Twitch channel or YouTube live link");input.addView(url);gap(input,8);
            input.addView(text("Records the stream for up to 2 hours and cuts a clip around each chat spike. Keep the app open while monitoring.",14,MUTED,false));gap(input,12);
            input.addView(softButton("Record 3 minutes instead (no chat)",()->importLink(url.getText().toString().trim(),true)));gap(input,10);
            input.addView(text("Twitch: https://www.twitch.tv/channel • YouTube: a live watch, youtu.be, or channel /live link.",14,MUTED,false));
        } else {
            input.addView(text(source==null?"Choose a video from your device":title,15,MUTED,false));gap(input,12);
            input.addView(softButton("Choose video",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,1);}));gap(input,10);
            url.setHint("Paste a video link");input.addView(url);gap(input,10);
            input.addView(softButton("Import video link",()->importLink(url.getText().toString().trim(),false)));
        }
        body.addView(input);gap(body,14);
        LinearLayout settings=cardWithTitle("⚙","Clip settings","Length and framing");
        settings.addView(text("Clip length",12,MUTED,false));gap(settings,6);
        String[] lengthNames={"10 s","20 s","30 s","60 s","120 s","180 s"};int[] seconds={20,10,30,60,120,180};
        int lengthIndex=0;for(int i=0;i<seconds.length;i++)if(seconds[i]==chosenLength)lengthIndex=i;
        settings.addView(choices(lengthNames,lengthIndex,i->chosenLength=seconds[i]));gap(settings,10);
        settings.addView(text("Clips",12,MUTED,false));gap(settings,6);
        settings.addView(choices(new String[]{"1","2","3","4","5"},chosenCount-1,i->chosenCount=i+1));gap(settings,10);
        settings.addView(text("Output: 9:16 vertical • H.264 MP4",12,MUTED,false));gap(settings,12);Switch highlights=new Switch(this);highlights.setChecked(autoHighlights);if(!liveMode){settings.addView(switchRow("Find automatic highlights","Loudness and reaction peaks",highlights));gap(settings,6);settings.addView(text("Peaks suggest clips, but don't guarantee viral moments.",12,MUTED,false));gap(settings,10);}Switch blur=new Switch(this);blur.setChecked(blurBackground);settings.addView(switchRow("Blurred background","Cinematic framing behind the 9:16 video",blur));gap(settings,6);
        Switch crop=new Switch(this);crop.setChecked(fillFrame);settings.addView(switchRow("Fill the frame","Crop to cover 9:16 instead of a blurred fit",crop));gap(settings,8);
        Switch strong=new Switch(this);strong.setChecked(onlyStrong);settings.addView(switchRow("Only strong moments","Fewer clips rather than filler segments",strong));gap(settings,10);
        settings.addView(text("Output quality",12,MUTED,false));gap(settings,6);
        Spinner quality=new Spinner(this);quality.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"1080p (best)","720p (faster)"}));settings.addView(quality);gap(settings,10);
        settings.addView(text("Caption timing",12,MUTED,false));gap(settings,6);
        Spinner timing=new Spinner(this);timing.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Captions on time","Captions 0.2 s earlier","Captions 0.4 s earlier","Captions 0.2 s later","Captions 0.4 s later"}));settings.addView(timing);gap(settings,10);
        body.addView(settings);gap(body,14);
        LinearLayout hooks=cardWithTitle("T","Hook Title Header","Viral text on the top blurred area");
        EditText hook=field("Auto-hook from the title, or type your own",hookText);hook.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(45)});
        java.util.LinkedHashSet<String> hookIdeas=new java.util.LinkedHashSet<>(savedHeadlines());
        hookIdeas.add("WAIT FOR IT!");hookIdeas.add("HE DID NOT EXPECT THIS!");hookIdeas.add("NOBODY SAW THIS");hookIdeas.add("THIS CHANGES EVERYTHING");hookIdeas.add("YOU WON'T BELIEVE THIS");hookIdeas.add("THE MOMENT IT HAPPENED");
        for(String quickText:hookIdeas){TextView quick=badge(quickText,0xffF3F1FC,INK);quick.setClickable(true);quick.setOnClickListener(v->hook.setText(quickText));LinearLayout.LayoutParams qp=new LinearLayout.LayoutParams(-2,-2);qp.rightMargin=dp(6);quickHooks.addView(quick,qp);}
        HorizontalScrollView quickScroll=new HorizontalScrollView(this);quickScroll.setHorizontalScrollBarEnabled(false);quickScroll.addView(quickHooks);hooks.addView(quickScroll);gap(hooks,10);
        hooks.addView(hook);
        Spinner hookPosition=new Spinner(this);hookPosition.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Hook at the top","Hook in the middle"}));hookPosition.setSelection(hookMiddle?1:0);gap(hooks,8);hooks.addView(hookPosition);gap(hooks,8);
        body.addView(hooks);gap(body,10);
        if(!liveMode){body.addView(softButton("Suggest title & hashtags",this::suggest));gap(body,14);}
        LinearLayout watermarkCard=cardWithTitle("@","Watermark on clips","Your handle, in the bottom right");
        Switch mark=new Switch(this);mark.setChecked(watermarkOn);watermarkCard.addView(switchRow("Watermark on clips","Your handle or logo, bottom right",mark));gap(watermarkCard,10);
        EditText markText=field("Watermark text, like @yourhandle",watermarkText);watermarkCard.addView(markText);gap(watermarkCard,8);
        watermarkCard.addView(text(watermarkLogo==null?"No logo image: the text above is used instead.":"A logo image replaces the text.",12,MUTED,false));gap(watermarkCard,8);
        LinearLayout markRow=row();markRow.addView(softButton("Choose logo image",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,2);}),new LinearLayout.LayoutParams(0,dp(44),1));
        if(watermarkLogo!=null){gapX(markRow,8);markRow.addView(softButton("Remove logo",()->{watermarkLogo=null;getSharedPreferences("settings",MODE_PRIVATE).edit().remove("watermarkLogo").apply();home();}),new LinearLayout.LayoutParams(0,dp(44),1));}
        watermarkCard.addView(markRow);gap(watermarkCard,8);
        Switch moving=new Switch(this);moving.setChecked(movingWatermark);watermarkCard.addView(switchRow("Moving watermark","Bobs slowly up and down",moving));gap(watermarkCard,8);
        watermarkCard.addView(text("Watermark position",12,MUTED,false));gap(watermarkCard,6);
        Spinner placement=new Spinner(this);placement.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Top left","Top right","Bottom left","Bottom right"}));placement.setSelection(watermarkPlacement);watermarkCard.addView(placement);gap(watermarkCard,8);
        if(watermarkRemoved){LinearLayout removed=row();removed.addView(badge("Watermark removed for this session",LAV,PURPLE));watermarkCard.addView(removed);}
        else watermarkCard.addView(softButton("Remove watermark (watch an ad)",this::adScreen));
        body.addView(watermarkCard);gap(body,14);
        LinearLayout captions=cardWithTitle("CC","Auto-captions","Burned-in word-by-word subtitles");
        Switch captionSwitch=new Switch(this);captionSwitch.setChecked(captionsEnabled);captions.addView(switchRow("Word-by-word captions","Matches the spoken words",captionSwitch));gap(captions,10);
        captions.addView(text("Select caption style",12,INK,true));gap(captions,8);
        Spinner style=new Spinner(this);style.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,CaptionOverlay.STYLES));style.setSelection(selectedStyle);style.setVisibility(View.GONE);captions.addView(style);
        captions.addView(styleTiles(style));gap(captions,12);
        captions.addView(text("Speech model",12,INK,true));gap(captions,6);
        Spinner model=new Spinner(this);String[] modelNames=new String[SpeechModels.ALL.length];for(int i=0;i<modelNames.length;i++)modelNames[i]=SpeechModels.ALL[i].name()+(SpeechModels.installed(this,SpeechModels.ALL[i])?" • Downloaded":" • Not downloaded");model.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,modelNames));if(selectedModel!=null)model.setSelection(Arrays.asList(SpeechModels.ALL).indexOf(selectedModel));captions.addView(model);gap(captions,10);
        Switch hinglish=new Switch(this);hinglish.setChecked(romanizeHindi);captions.addView(switchRow("Hindi in Latin letters","Hinglish captions",hinglish));gap(captions,8);
        captions.addView(text("Captions are generated on-device. Choose a downloaded model matching the spoken language.",12,MUTED,false));gap(captions,10);
        captions.addView(softButton("Download speech model",this::models));body.addView(captions);gap(body,16);
        Button make=button(liveMode?"Start chat-spike monitoring":"Create clips",()->{captionsEnabled=captionSwitch.isChecked();autoHighlights=highlights.isChecked();blurBackground=blur.isChecked();romanizeHindi=hinglish.isChecked();selectedStyle=style.getSelectedItemPosition();selectedModel=SpeechModels.ALL[model.getSelectedItemPosition()];hookText=hook.getText().toString().trim();rememberHeadline(hookText);watermarkOn=mark.isChecked();watermarkText=markText.getText().toString().trim();fillFrame=crop.isChecked();onlyStrong=strong.isChecked();outputHeight=quality.getSelectedItemPosition()==0?1920:1280;captionOffsetMs=new int[]{0,-200,-400,200,400}[timing.getSelectedItemPosition()];movingWatermark=moving.isChecked();hookMiddle=hookPosition.getSelectedItemPosition()==1;watermarkPlacement=placement.getSelectedItemPosition();getSharedPreferences("settings",MODE_PRIVATE).edit().putBoolean("movingWatermark",movingWatermark).putBoolean("hookMiddle",hookMiddle).putInt("watermarkPlacement",watermarkPlacement).apply();getSharedPreferences("settings",MODE_PRIVATE).edit().putBoolean("watermark",watermarkOn).putString("watermarkText",watermarkText).apply();if(captionsEnabled&&!SpeechModels.installed(this,selectedModel)){message("Download the selected speech model in AI Models & Tools first.");return;}if(liveMode){startLive(url.getText().toString().trim(),chosenLength);return;}if(source==null){message("Choose a video first.");return;}beginExport(chosenLength,chosenCount);});body.addView(make,new LinearLayout.LayoutParams(-1,dp(50)));gap(body,12);
        LinearLayout navRow=row();
        navRow.addView(softButton("My Viral Videos",this::vaultScreen),new LinearLayout.LayoutParams(0,dp(44),1));gapX(navRow,8);
        navRow.addView(softButton("Peak Hunt",this::gameScreen),new LinearLayout.LayoutParams(0,dp(44),1));gapX(navRow,8);
        navRow.addView(softButton("AI Models",this::models),new LinearLayout.LayoutParams(0,dp(44),1));
        body.addView(navRow);gap(body,12);
        status=text("",14,MUTED,false);body.addView(status);
    }
    private void importLink(String link,boolean live){
        Uri uri=Uri.parse(link);if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null){message("Enter a valid HTTPS video link.");return;}
        if(transcriptionThread!=null||transformer!=null){message("Wait for the current operation to finish.");return;}
        new AlertDialog.Builder(this).setMessage("Only import videos you have permission to download. Links are sent to the video provider. "+(live?"Recording stops after approximately three minutes.":"Downloads can use substantial data and storage.")).setNegativeButton("Cancel",null).setPositiveButton("Continue",(dialog,which)->{
            int generation=++exportGeneration;String process="import-"+UUID.randomUUID();downloadProcess=process;status.setText(live?"Recording live stream…":"Downloading video…");
            transcriptionThread=new Thread(()->{java.io.File file=new java.io.File(getCacheDir(),process+".mp4");try{
                com.yausername.youtubedl_android.YoutubeDL.getInstance().init(getApplicationContext());com.yausername.ffmpeg.FFmpeg.getInstance().init(getApplicationContext());
                com.yausername.youtubedl_android.YoutubeDLRequest request=new com.yausername.youtubedl_android.YoutubeDLRequest(link);request.addOption("--no-playlist");request.addOption("-f","best[ext=mp4]/best");request.addOption("-o",file.getAbsolutePath());
                if(live)request.addOption("--download-sections","*0-180");
                com.yausername.youtubedl_android.YoutubeDL.getInstance().execute(request,process);
                if(!file.isFile()||file.length()==0)throw new java.io.IOException("No video was downloaded.");
                runOnUiThread(()->{if(generation!=exportGeneration){file.delete();return;}transcriptionThread=null;downloadProcess=null;if(importedVideo!=null)importedVideo.delete();importedVideo=file;source=Uri.fromFile(file);title=live?"Live stream recording":"Imported video";liveMode=false;home();});
            }catch(Exception e){file.delete();runOnUiThread(()->{if(generation!=exportGeneration)return;transcriptionThread=null;downloadProcess=null;status.setText("Import failed.");message("Couldn't import this link: "+e.getMessage());});}});transcriptionThread.start();
        }).show();
    }
    private void beginExport(int seconds,int count) {
        if(transcriptionThread!=null||transformer!=null){message("Wait for the current operation to finish.");return;}
        try (android.media.MediaMetadataRetriever reader=new android.media.MediaMetadataRetriever()) {
            reader.setDataSource(this,source);
            sourceDuration=Long.parseLong(reader.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
        } catch(Exception e){message("Could not read this video. Try another file.");return;}
        if(sourceDuration<=0){message("This video has no readable duration.");return;}
        if(sourceDuration < (count-1)*seconds*1000L+1){message("The video is too short for that many clips. Choose fewer clips or a shorter duration.");return;}
        requestedSeconds=seconds;pendingCount=count;clipIndex=0;batchId=UUID.randomUUID().toString();batchTitle=title;batchSource=source;
        hookBitmap=hookText.isEmpty()?null:makeHookBitmap(hookText);
        exportGeneration++;
        if(!autoHighlights){picks=new ArrayList<>();for(int i=0;i<count;i++)picks.add(new Highlight.Pick(i*seconds*1000L,"Consecutive segment"));saveDraft();exportNext();return;}
        int generation=exportGeneration;Uri input=batchSource;status.setText("Analyzing audio activity… Keep the app open.");
        transcriptionThread=new Thread(()->{try{Highlight.Signal signal=AudioHighlights.analyze(getApplicationContext(),input);List<Highlight.Pick> found=Highlight.chooseMany(signal,sourceDuration,seconds*1000L,count,!onlyStrong);runOnUiThread(()->{if(generation!=exportGeneration)return;transcriptionThread=null;if(found.isEmpty()){status.setText("Analysis failed.");message("No strong moment was found. Turn off 'Only strong moments' to also get evenly spaced clips.");return;}if(!onlyStrong&&found.size()<count){status.setText("Analysis failed.");message("Couldn't find enough non-overlapping segments. Try fewer clips.");return;}picks=found;pendingCount=onlyStrong?found.size():count;saveDraft();exportNext();});}catch(Exception e){runOnUiThread(()->{if(generation!=exportGeneration)return;transcriptionThread=null;status.setText("Analysis failed.");message("Couldn't analyze audio: "+e.getMessage());});}});transcriptionThread.start();
    }
    private Bitmap makeHookBitmap(String value) {
        Bitmap bitmap=Bitmap.createBitmap(1080,1920,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));p.setTextSize(66);
        while(p.measureText(value)>960 && p.getTextSize()>30)p.setTextSize(p.getTextSize()-2);
        float width=p.measureText(value);int top=hookMiddle?760:140;p.setColor(0xdd111827);canvas.drawRoundRect((1080-width)/2-24,top,(1080+width)/2+24,top+114,16,16,p);
        p.setColor(Color.WHITE);canvas.drawText(value,(1080-width)/2,top+88,p);return bitmap;
    }
    private void exportNext() {
        if(clipIndex>=pendingCount){activeOutput=null;hookBitmap=null;Runnable done=batchDone;batchDone=null;batchFailed=null;if(done!=null)done.run();else{Draft.clear(draftFile());draft=null;vaultScreen();}return;}
        long start=picks.get(clipIndex).startMs(),end=Math.min(sourceDuration,start+requestedSeconds*1000L);
        if(captionsEnabled){
            int generation=exportGeneration;Uri input=batchSource;SpeechModels.Spec model=selectedModel;int style=selectedStyle;
            status.setText("Generating captions for clip "+(clipIndex+1)+" of "+pendingCount+"… Keep the app open.");
            transcriptionThread=new Thread(()->{try{
                List<Highlight.Word> raw=Transcription.recognize(getApplicationContext(),input,model,start,end);
                List<Highlight.Word> words=romanizeHindi?Hinglish.romanize(raw):raw;
                Suggest.Suggestion suggestion=words.isEmpty()?null:Suggest.of(words);
                runOnUiThread(()->{if(generation!=exportGeneration)return;transcriptionThread=null;if(words.isEmpty()&&batchDone==null)new AlertDialog.Builder(this).setMessage("No speech was recognized in this clip. Export without captions?").setNegativeButton("Cancel",(d,w)->cancelExport()).setPositiveButton("Export",(d,w)->renderClip(start,end,Collections.emptyList(),style,null)).show();else renderClip(start,end,words,style,suggestion);});
            }catch(Exception e){runOnUiThread(()->{if(generation!=exportGeneration)return;transcriptionThread=null;fail("Caption generation failed.","Could not generate captions: "+e.getMessage());});}});transcriptionThread.start();
        } else renderClip(start,end,Collections.emptyList(),selectedStyle,null);
    }
    private void renderClip(long start,long end,List<Highlight.Word> words,int style,Suggest.Suggestion suggestion) {
        int generation=exportGeneration;
        String id=UUID.randomUUID().toString();activeOutput=vault.video(id);java.io.File output=activeOutput;
        status.setText("Exporting clip "+(clipIndex+1)+" of "+pendingCount+"… Keep the app open.");
        Bitmap hook=hookBitmap;
        if(hook==null&&hookText.isEmpty()&&suggestion!=null)hook=makeHookBitmap(suggestion.title());
        final Bitmap clipHook=hook;
        String extra=suggestion==null?"":" • "+Suggest.hashtags(suggestion);
        final Bitmap clipMark=watermarkOn&&!watermarkRemoved&&!movingWatermark?Watermark.frame(this,watermarkText,watermarkLogo==null?null:Uri.parse(watermarkLogo),watermarkPlacement):null;
        final Bitmap clipMoving=watermarkOn&&!watermarkRemoved&&movingWatermark?Watermark.mark(this,watermarkText,watermarkLogo==null?null:Uri.parse(watermarkLogo)):null;
        List<Highlight.Word> timed=words;
        if(captionOffsetMs!=0&&!words.isEmpty()){
            timed=new ArrayList<>();
            for(Highlight.Word word:words){
                long from=word.startMs()+captionOffsetMs,to=word.endMs()+captionOffsetMs;
                if(to>0)timed.add(new Highlight.Word(word.text(),Math.max(0,from),Math.max(1,to)));
            }
        }
        var item=new MediaItem.Builder().setUri(batchSource).setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(start).setEndPositionMs(end).build()).build();
        List<androidx.media3.common.Effect> effects=new ArrayList<>();effects.add(blurBackground?new BlurBackground(fillFrame,outputHeight):Presentation.createForWidthAndHeight(outputHeight*9/16,outputHeight,fillFrame?Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP:Presentation.LAYOUT_SCALE_TO_FIT));
        List<androidx.media3.effect.TextureOverlay> overlays=new ArrayList<>();
        if(clipHook!=null) overlays.add(BitmapOverlay.createStaticBitmapOverlay(clipHook));
        if(clipMark!=null) overlays.add(BitmapOverlay.createStaticBitmapOverlay(clipMark));
        if(clipMoving!=null) overlays.add(new WatermarkOverlay(clipMoving,watermarkPlacement));
        if(!timed.isEmpty()) overlays.add(new CaptionOverlay(timed,style));
        if(!overlays.isEmpty()) effects.add(new OverlayEffect(overlays));
        var edited=new EditedMediaItem.Builder(item).setEffects(new Effects(Collections.emptyList(),effects)).build();
        transformer=new Transformer.Builder(this).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(new Transformer.Listener(){
            @Override public void onCompleted(Composition c,ExportResult result){if(generation!=exportGeneration){output.delete();return;}try {var clip=new Vault.Clip(id,batchId,batchTitle,"On-device video",System.currentTimeMillis(),result.durationMs,picks.get(clipIndex).reason()+extra);vault.add(clip);transformer=null;activeOutput=null;clipIndex++;saveDraft();exportNext();}catch(Exception e){output.delete();activeOutput=null;transformer=null;hookBitmap=null;fail("Export failed.","Could not save clip: "+e.getMessage());}}
            @Override public void onError(Composition c,ExportResult r,ExportException e){output.delete();if(generation!=exportGeneration)return;activeOutput=null;transformer=null;hookBitmap=null;fail("Export failed. Previously saved clips remain in the vault.","Export failed: "+e.getMessage());}
        }).build();
        try {transformer.start(edited,output.getAbsolutePath());} catch(Exception e){transformer=null;activeOutput=null;output.delete();hookBitmap=null;fail("Export failed.",String.valueOf(e.getMessage()));}
    }
    private void fail(String statusText,String detail){java.util.function.Consumer<String> failed=batchFailed;batchDone=null;batchFailed=null;if(failed!=null){failed.accept(detail);return;}status.setText(statusText);message(detail);}
    private void startLive(String link,int seconds){
        String site=LiveMonitor.site(link);
        if(site==null){message("Paste a Twitch channel link (https://www.twitch.tv/channel) or a YouTube live link (a live watch link, a youtu.be link, or a channel's /live page).");return;}
        if(transcriptionThread!=null||transformer!=null){message("Wait for the current operation to finish.");return;}
        String id=LiveMonitor.TWITCH.equals(site)?LiveMonitor.channel(link):LiveMonitor.videoId(link);
        if(id!=null){confirmLive(site,id,seconds);return;}
        if(status!=null)status.setText("Finding the live video…");
        new Thread(()->{
            String found=LiveMonitor.videoIdFromPage(link);
            runOnUiThread(()->{if(status!=null)status.setText("");if(found==null){message("Couldn't find a live video at that link. Open the stream and paste its watch link.");return;}confirmLive(site,found,seconds);});
        },"live-resolve").start();
    }
    private void confirmLive(String site,String id,int seconds){
        String name=LiveMonitor.TWITCH.equals(site)?"twitch.tv/"+id:"youtube.com/watch?v="+id;
        new AlertDialog.Builder(this).setMessage("Only clip streams you have permission to use. DigiClips will record "+name+" and read its public chat anonymously for up to 2 hours, cutting a clip around each chat spike. Recording can use about 1–3 GB of storage per hour, and the app must stay open.").setNegativeButton("Cancel",null).setPositiveButton("Start",(d,w)->{
            liveFolder=new java.io.File(getCacheDir(),"live-"+UUID.randomUUID());
            if(!liveFolder.mkdirs()){message("Couldn't create storage for the recording.");return;}
            liveClipMs=seconds*1000L;liveBatch=UUID.randomUUID().toString();liveTitle=(LiveMonitor.TWITCH.equals(site)?"Twitch live: ":"YouTube live: ")+id;liveHook=hookText.isEmpty()?null:makeHookBitmap(hookText);
            liveClips=0;liveFailed=0;liveQueue.clear();liveStopped=false;liveCutting=false;liveEndReason=null;liveLogText.setLength(0);
            LiveMonitor[] self=new LiveMonitor[1];
            self[0]=new LiveMonitor(getApplicationContext(),site,id,liveFolder,liveClipMs*2/3,liveClipMs-liveClipMs*2/3,2*60*60*1000L,new LiveMonitor.Listener(){
                @Override public void onStatus(String text){runOnUiThread(()->{if(monitor==self[0]&&!liveStopped&&liveInfo!=null)liveInfo.setText(text);});}
                @Override public void onSpike(LiveMonitor.Spike spike){runOnUiThread(()->{if(monitor!=self[0])return;liveQueue.add(spike);liveLog(String.format(Locale.US,"Chat spike: %d messages in 10 s (baseline %.1f). Clip queued.",spike.messages(),spike.baseline()));nextLiveClip();});}
                @Override public void onStopped(String reason){runOnUiThread(()->{if(monitor!=self[0])return;liveStopped=true;liveEndReason=reason;liveLog(reason==null?"Monitoring stopped.":reason);nextLiveClip();});}
            });
            monitor=self[0];
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            liveLog("Started monitoring "+name+".");
            liveScreen();
            monitor.start();
        }).show();
    }
    private void liveScreen(){
        base("Live Chat Monitor",false);
        LinearLayout info=card();info.addView(text(monitor.display(),18,INK,true));gap(info,10);
        liveInfo=text(liveStopped?"":"Starting…",15,MUTED,false);info.addView(liveInfo);gap(info,10);
        liveCount=text("",15,PURPLE,true);info.addView(liveCount);gap(info,6);
        status=text("",14,MUTED,false);info.addView(status);body.addView(info);gap(body,14);
        liveButton=button("",this::liveAction);body.addView(liveButton,new LinearLayout.LayoutParams(-1,dp(52)));gap(body,10);
        body.addView(button("My Viral Videos",this::vaultScreen));gap(body,16);
        LinearLayout activity=card();activity.addView(text("Activity",16,INK,true));gap(activity,8);liveLog=text(liveLogText.toString(),14,MUTED,false);activity.addView(liveLog);body.addView(activity);
        updateLive();
    }
    private boolean liveDone(){return liveStopped&&!liveCutting&&liveQueue.isEmpty();}
    private void updateLive(){
        if(monitor==null||liveButton==null||liveCount==null||liveInfo==null)return;
        liveCount.setText("Clips saved: "+liveClips+(liveFailed>0?"  •  Failed: "+liveFailed:"")+(liveQueue.isEmpty()&&!liveCutting?"":"  •  Cutting: "+(liveQueue.size()+(liveCutting?1:0))));
        if(liveDone()){liveInfo.setText("Monitoring finished."+(liveEndReason==null?"":"\n"+liveEndReason));liveButton.setText("Done");}
        else if(liveStopped){liveInfo.setText("Monitoring stopped. Finishing the remaining clips…");liveButton.setText("Cancel remaining clips");}
        else liveButton.setText("Stop monitoring");
    }
    private void liveAction(){
        if(monitor==null)return;
        if(liveDone()){boolean any=liveClips>0;monitor=null;liveButton=null;liveInfo=null;liveLog=null;liveCount=null;liveHook=null;if(any)vaultScreen();else home();}
        else if(liveStopped)new AlertDialog.Builder(this).setMessage("Cancel the clips still being cut? Saved clips stay in the vault.").setNegativeButton("Keep working",null).setPositiveButton("Cancel clips",(d,w)->abortLive()).show();
        else new AlertDialog.Builder(this).setMessage("Stop monitoring? Clips for spikes already found will still be cut.").setNegativeButton("Keep monitoring",null).setPositiveButton("Stop",(d,w)->stopLive()).show();
    }
    private void stopLive(){if(monitor!=null&&!liveStopped)monitor.stop(null,true);}
    private void abortLive(){
        if(monitor==null)return;
        if(!liveStopped)monitor.stop(null,false);
        exportGeneration++;liveQueue.clear();Process cut=liveCutProcess;if(cut!=null)cut.destroy();
        batchDone=null;batchFailed=null;if(transcriptionThread!=null){transcriptionThread.interrupt();transcriptionThread=null;}if(transformer!=null){transformer.cancel();transformer=null;}if(activeOutput!=null)activeOutput.delete();activeOutput=null;hookBitmap=null;
        liveCutting=false;liveLog("Remaining clips cancelled.");nextLiveClip();
    }
    private void liveLog(String line){
        liveLogText.insert(0,android.text.format.DateFormat.format("HH:mm:ss",System.currentTimeMillis())+"  "+line+"\n");
        int cut=liveLogText.length()>4000?liveLogText.lastIndexOf("\n",4000):-1;if(cut>0)liveLogText.setLength(cut+1);
        if(liveLog!=null)liveLog.setText(liveLogText.toString());
        updateLive();
    }
    private void nextLiveClip(){
        if(monitor==null||liveCutting)return;
        LiveMonitor.Spike spike=liveQueue.poll();
        if(spike==null){if(liveStopped){if(liveFolder!=null){SpeechModels.clear(liveFolder);liveFolder=null;}getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}updateLive();return;}
        java.io.File recording=monitor.recording();
        if(recording==null){liveFailed++;liveLog("Skipped a spike: nothing has been recorded yet.");nextLiveClip();return;}
        liveCutting=true;updateLive();status.setText("Cutting the clip from the recording…");
        int generation=exportGeneration;
        new Thread(()->{try{
            java.io.File segment=cutSegment(recording,spike.startMs(),liveClipMs);
            runOnUiThread(()->{if(generation!=exportGeneration||monitor==null){segment.delete();return;}exportLiveSegment(segment,spike);});
        }catch(Exception e){runOnUiThread(()->{if(generation!=exportGeneration||monitor==null)return;liveCutting=false;liveFailed++;liveLog("Clip failed: "+e.getMessage());nextLiveClip();});}},"live-cut").start();
    }
    private void exportLiveSegment(java.io.File segment,LiveMonitor.Spike spike){
        long duration=liveClipMs;
        try(android.media.MediaMetadataRetriever reader=new android.media.MediaMetadataRetriever()){reader.setDataSource(segment.getAbsolutePath());duration=Long.parseLong(reader.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));}catch(Exception ignored){}
        batchSource=Uri.fromFile(segment);batchTitle=liveTitle;batchId=liveBatch;sourceDuration=Math.max(1,duration);requestedSeconds=(int)(liveClipMs/1000)+5;pendingCount=1;clipIndex=0;hookBitmap=liveHook;
        picks=Collections.singletonList(new Highlight.Pick(0,String.format(Locale.US,"Live chat spike — %d messages in 10 s (baseline %.1f)",spike.messages(),spike.baseline())));
        exportGeneration++;
        batchDone=()->{segment.delete();liveCutting=false;liveClips++;liveLog("Clip "+liveClips+" saved to the vault.");if(status!=null)status.setText("");nextLiveClip();};
        batchFailed=detail->{segment.delete();liveCutting=false;liveFailed++;liveLog("Clip failed: "+detail);if(status!=null)status.setText("");nextLiveClip();};
        exportNext();
    }
    private java.io.File cutSegment(java.io.File recording,long startMs,long lengthMs) throws Exception {
        com.yausername.youtubedl_android.YoutubeDL.getInstance().init(getApplicationContext());com.yausername.ffmpeg.FFmpeg.getInstance().init(getApplicationContext());
        java.io.File dir=new java.io.File(getCacheDir(),LiveMonitor.SEGMENTS);if(!dir.isDirectory()&&!dir.mkdirs())throw new java.io.IOException("Couldn't create clip storage.");
        java.io.File out=new java.io.File(dir,UUID.randomUUID()+".mp4");
        String packages=new java.io.File(getNoBackupFilesDir(),"youtubedl-android/packages").getAbsolutePath();
        ProcessBuilder builder=new ProcessBuilder(new java.io.File(getApplicationInfo().nativeLibraryDir,"libffmpeg.so").getAbsolutePath(),"-y","-v","error",
            "-ss",String.format(Locale.US,"%.3f",startMs/1000.0),"-i",recording.getAbsolutePath(),"-t",String.format(Locale.US,"%.3f",lengthMs/1000.0),
            "-map","0:v:0","-map","0:a:0?","-c","copy","-movflags","+faststart",out.getAbsolutePath());
        builder.environment().put("LD_LIBRARY_PATH",packages+"/python/usr/lib:"+packages+"/ffmpeg/usr/lib");
        builder.redirectErrorStream(true);
        Process process=builder.start();liveCutProcess=process;
        try{
            java.io.ByteArrayOutputStream log=new java.io.ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
            try(java.io.InputStream in=process.getInputStream()){while((n=in.read(buffer))!=-1)if(log.size()<65536)log.write(buffer,0,n);}
            if(!process.waitFor(120,java.util.concurrent.TimeUnit.SECONDS)){process.destroy();throw new java.io.IOException("Cutting the clip timed out.");}
            if(process.exitValue()!=0||!out.isFile()||out.length()==0){String[] lines=log.toString("UTF-8").trim().split("\n");String last=lines[lines.length-1].trim();throw new java.io.IOException(last.isEmpty()?"FFmpeg couldn't cut the recording.":last);}
            return out;
        }catch(Exception e){out.delete();throw e;}finally{liveCutProcess=null;}
    }
    private void vaultScreen() {
        base("My Viral Videos",true);List<Vault.Clip> clips=vault.all();Map<String,List<Vault.Clip>> groups=new LinkedHashMap<>();for(Vault.Clip c:clips)groups.computeIfAbsent(c.source(),k->new ArrayList<>()).add(c);
        LinearLayout summary=row();summary.addView(badge(groups.size()+" videos",LAV,PURPLE));gapX(summary,6);summary.addView(badge(clips.size()+" clips",0xffF1F0F7,MUTED));body.addView(summary);gap(body,14);
        if(clips.isEmpty())body.addView(text("Your exported clips will appear here.",14,MUTED,false));
        for(List<Vault.Clip> group:groups.values()){Vault.Clip first=group.get(0);LinearLayout card=card();card.setBackground(rounded(0xffF7F4FF,0xffE3DBFF,18));LinearLayout top=row();top.addView(thumbnail(first));LinearLayout details=column();LinearLayout.LayoutParams d=new LinearLayout.LayoutParams(0,-2,1);d.leftMargin=dp(12);details.addView(text(first.title(),15,INK,true));gap(details,6);details.addView(text(group.size()+" viral clip(s) available  ›",12,PURPLE,true));top.addView(details,d);card.addView(top);card.setOnClickListener(v->groupScreen(first.source()));body.addView(card);gap(body,12);}
        gap(body,6);
        LinearLayout vaultRow=row();
        vaultRow.addView(softButton("Storage",this::storageScreen),new LinearLayout.LayoutParams(0,dp(44),1));gapX(vaultRow,8);
        vaultRow.addView(button("+  New Clip",this::home),new LinearLayout.LayoutParams(0,dp(44),1));
        body.addView(vaultRow);
    }
    /** The saved headlines typed so far, newest first. */
    private java.util.List<String> savedHeadlines(){
        String raw=getSharedPreferences("settings",MODE_PRIVATE).getString("headlines","");
        java.util.List<String> list=new ArrayList<>();
        for(String part:raw.split("\n"))if(!part.trim().isEmpty())list.add(part.trim());
        return list;
    }
    /** Keeps a headline as a chip, five at most and without repeats. */
    private void rememberHeadline(String headline){
        String value=headline.trim();
        if(value.isEmpty())return;
        java.util.List<String> list=savedHeadlines();
        list.removeIf(kept->kept.equalsIgnoreCase(value));
        list.add(0,value);
        while(list.size()>5)list.remove(list.size()-1);
        getSharedPreferences("settings",MODE_PRIVATE).edit().putString("headlines",String.join("\n",list)).apply();
    }
    private void storageScreen(){
        base("Storage",true);
        List<Vault.Clip> clips=vault.all();
        Map<String,List<Vault.Clip>> groups=new LinkedHashMap<>();
        for(Vault.Clip c:clips)groups.computeIfAbsent(c.source(),k->new ArrayList<>()).add(c);
        long clipBytes=0;
        for(Vault.Clip c:clips)clipBytes+=vault.video(c.id()).length()+vault.image(c.id()).length();
        LinearLayout summary=cardWithTitle("▤","Storage used","Clips and source videos");
        summary.addView(text(size(clipBytes),28,INK,true));gap(summary,6);
        summary.addView(text(clips.size()+" clip(s) in "+groups.size()+" video(s)",12,MUTED,false));
        body.addView(summary);gap(body,14);
        if(clips.isEmpty())body.addView(text("Nothing stored yet. Your clips appear here with their size.",14,MUTED,false));
        for(List<Vault.Clip> group:groups.values()){
            Vault.Clip first=group.get(0);
            long bytes=0;
            for(Vault.Clip c:group)bytes+=vault.video(c.id()).length()+vault.image(c.id()).length();
            LinearLayout card=card();LinearLayout top=row();top.addView(thumbnail(first));
            LinearLayout details=column();LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=dp(12);
            details.addView(text(first.title(),15,INK,true));gap(details,4);
            details.addView(text(group.size()+" clip(s) • "+size(bytes),12,MUTED,false));
            top.addView(details,p);card.addView(top);gap(card,10);
            card.addView(softButton("Delete this video and its clips",()->deleteGroup(group)));
            body.addView(card);gap(body,12);
        }
        body.addView(text("Clips and source videos stay on this device. Nothing is uploaded.",12,MUTED,false));
    }
    private void deleteGroup(List<Vault.Clip> group){
        new AlertDialog.Builder(this).setMessage("Delete "+group.size()+" clip(s) of this video? This cannot be undone.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{for(Vault.Clip c:group)vault.delete(c);storageScreen();}).show();
    }
    private static String size(long bytes){
        if(bytes>=1024L*1024*1024)return String.format(Locale.US,"%.1f GB",bytes/1024.0/1024/1024);
        if(bytes>=1024L*1024)return String.format(Locale.US,"%.1f MB",bytes/1024.0/1024);
        if(bytes>=1024)return String.format(Locale.US,"%.0f KB",bytes/1024.0);
        return bytes+" B";
    }
    private ImageView thumbnail(Vault.Clip clip){ImageView image=new ImageView(this);image.setBackground(rounded(0xffE9E6F5,0,12));image.setClipToOutline(true);image.setImageURI(Uri.fromFile(vault.image(clip.id())));image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setLayoutParams(new LinearLayout.LayoutParams(dp(78),dp(86)));return image;}
    private void groupScreen(String sourceId){
        List<Vault.Clip> group=new ArrayList<>();for(Vault.Clip c:vault.all())if(c.source().equals(sourceId))group.add(c);if(group.isEmpty()){vaultScreen();return;}
        base(group.get(0).title(),true);body.addView(text(group.size()+" clip(s) from this video",12,MUTED,false));gap(body,14);
        int i=1;for(Vault.Clip c:group){LinearLayout item=card();LinearLayout top=row();top.addView(thumbnail(c));LinearLayout details=column();LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);params.leftMargin=dp(12);LinearLayout titleRow=row();titleRow.addView(text("Clip "+i++,15,INK,true),new LinearLayout.LayoutParams(0,-2,1));titleRow.addView(badge("9:16 Shorts",LAV,PURPLE));details.addView(titleRow);gap(details,6);details.addView(text("Duration: "+c.duration()/1000+"s",12,PURPLE,true));gap(details,4);details.addView(text(android.text.format.DateFormat.format("dd MMM, hh:mm a",c.created()).toString(),11,MUTED,false));top.addView(details,params);item.addView(top);gap(item,12);
            LinearLayout actions=row();actions.addView(softButton("▶  Play Clip",()->clipScreen(c)),new LinearLayout.LayoutParams(0,dp(42),1));gapX(actions,8);actions.addView(iconButton("↓",PURPLE,()->save(c)));gapX(actions,6);actions.addView(iconButton("↗",PURPLE,()->share(c)));gapX(actions,6);actions.addView(iconButton("✕",RED,()->new AlertDialog.Builder(this).setMessage("Delete this clip?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(dialog,w)->{vault.delete(c);groupScreen(sourceId);}).show()));item.addView(actions);body.addView(item);gap(body,12);}
        body.addView(softButton("Save all to Gallery",()->saveAll(group)));gap(body,12);
        body.addView(button("+  New Clip",this::home));
    }
    /** Writes every clip of this video to the Gallery, one after another. */
    private void saveAll(List<Vault.Clip> group){
        message("Saving "+group.size()+" clip(s) to the Gallery…");
        new Thread(()->{
            int saved=0;String failure=null;
            for(Vault.Clip c:group)try{vault.gallery(c);saved++;}catch(Exception e){failure=e.getMessage();break;}
            int total=saved;String error=failure;
            runOnUiThread(()->message(error==null?"Saved "+total+" clip(s) to the Gallery.":"Saved "+total+" clip(s), then stopped: "+error));
        },"save-all").start();
    }
    private void save(Vault.Clip clip){new Thread(()->{try{vault.gallery(clip);runOnUiThread(()->message("Saved to Gallery."));}catch(Exception e){runOnUiThread(()->message("Couldn't save: "+e.getMessage()));}}).start();}
    private void share(Vault.Clip clip){Uri uri=FileProvider.getUriForFile(this,getPackageName()+".clips",vault.video(clip.id()));Intent send=new Intent(Intent.ACTION_SEND);send.setType("video/mp4");send.putExtra(Intent.EXTRA_STREAM,uri);send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(send,"Share clip"));}
    private void clipScreen(Vault.Clip clip) {
        base("Your Viral Clip",true);VideoView player=new VideoView(this);player.setVideoPath(vault.video(clip.id()).getAbsolutePath());MediaController controls=new MediaController(this);controls.setAnchorView(player);player.setMediaController(controls);player.setBackgroundColor(Color.BLACK);body.addView(player,new LinearLayout.LayoutParams(-1,dp(390)));player.setOnPreparedListener(mp->{player.setBackgroundColor(Color.TRANSPARENT);player.start();});gap(body,16);
        LinearLayout info=card();LinearLayout badges=row();badges.addView(badge("9:16 Shorts",LAV,PURPLE));gapX(badges,6);badges.addView(badge(clip.duration()/1000+"s Clip",0xffF1F0F7,MUTED));info.addView(badges);gap(info,12);info.addView(text(clip.title(),17,INK,true));gap(info,6);info.addView(text(clip.reason(),12,MUTED,false));body.addView(info);gap(body,14);
        body.addView(softButton("Trim clip",()->trimScreen(clip)));gap(body,10);
        body.addView(softButton("Rename clip",()->renameClip(clip)));gap(body,10);
        body.addView(button("↓  Save to Gallery",()->save(clip)),new LinearLayout.LayoutParams(-1,dp(48)));gap(body,10);
        LinearLayout clipActions=row();clipActions.addView(softButton("Share clip",()->share(clip)),new LinearLayout.LayoutParams(0,dp(44),1));gapX(clipActions,8);clipActions.addView(softButton("Delete clip",()->new AlertDialog.Builder(this).setMessage("Delete this clip from the vault?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{vault.delete(clip);vaultScreen();}).show()),new LinearLayout.LayoutParams(0,dp(44),1));body.addView(clipActions);
    }
    /** Cuts a shorter clip out of a saved one, keeping it in the same video group. */
    private void trimScreen(Vault.Clip clip){
        long total=Math.max(1,clip.duration());
        base("Trim Clip",true);
        VideoView player=new VideoView(this);player.setVideoPath(vault.video(clip.id()).getAbsolutePath());
        MediaController controls=new MediaController(this);controls.setAnchorView(player);player.setMediaController(controls);
        player.setBackgroundColor(Color.BLACK);body.addView(player,new LinearLayout.LayoutParams(-1,dp(220)));
        player.setOnPreparedListener(mp->{mp.setVolume(0,0);player.start();});
        gap(body,14);
        final long[] range={0,Math.min(total,15000)};
        TextView summary=text(trimSummary(range[0],range[1]),14,PURPLE,true);body.addView(summary);gap(body,10);
        int seconds=(int)Math.max(1,total/1000);
        SeekBar startBar=new SeekBar(this);startBar.setMax(seconds);startBar.setProgress(0);body.addView(text("Start",12,MUTED,false));body.addView(startBar);gap(body,10);
        SeekBar endBar=new SeekBar(this);endBar.setMax(seconds);endBar.setProgress((int)(range[1]/1000));body.addView(text("End",12,MUTED,false));body.addView(endBar);gap(body,14);
        SeekBar.OnSeekBarChangeListener listener=new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar bar,int value,boolean fromUser){
                long start=startBar.getProgress()*1000L,end=endBar.getProgress()*1000L;
                if(end<start+1000){if(bar==startBar)endBar.setProgress((int)(start/1000)+1);else startBar.setProgress(Math.max(0,(int)(end/1000)-1));}
                range[0]=startBar.getProgress()*1000L;range[1]=Math.max(range[0]+1000,endBar.getProgress()*1000L);
                summary.setText(trimSummary(range[0],range[1]));
            }
            @Override public void onStartTrackingTouch(SeekBar bar){}
            @Override public void onStopTrackingTouch(SeekBar bar){}
        };
        startBar.setOnSeekBarChangeListener(listener);endBar.setOnSeekBarChangeListener(listener);
        Button saveTrim=button("Save trimmed clip",()->exportTrim(clip,range[0],range[1]));body.addView(saveTrim,new LinearLayout.LayoutParams(-1,dp(48)));gap(body,10);
        body.addView(softButton("Back to the clip",()->clipScreen(clip)));
    }
    private static String trimSummary(long start,long end){
        return String.format(Locale.US,"Trimmed clip: %d.%01d s to %d.%01d s (%.1f s)",start/1000,(start%1000)/100,end/1000,(end%1000)/100,(end-start)/1000.0);
    }
    private void exportTrim(Vault.Clip clip,long startMs,long endMs){
        if(transformer!=null||transcriptionThread!=null){message("Wait for the current operation to finish.");return;}
        String id=UUID.randomUUID().toString();java.io.File output=vault.video(id);
        var item=new MediaItem.Builder().setUri(Uri.fromFile(vault.video(clip.id()))).setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build()).build();
        transformer=new Transformer.Builder(this).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(new Transformer.Listener(){
            @Override public void onCompleted(Composition c,ExportResult result){try{var made=new Vault.Clip(id,clip.source(),clip.title(),"Trimmed clip",System.currentTimeMillis(),result.durationMs,"Trimmed from an earlier clip");vault.add(made);transformer=null;trimScreen(made);}catch(Exception e){output.delete();transformer=null;message("Couldn't save the trimmed clip: "+e.getMessage());}}
            @Override public void onError(Composition c,ExportResult r,ExportException e){output.delete();transformer=null;message("Trim failed: "+e.getMessage());}
        }).build();
        try{transformer.start(new EditedMediaItem.Builder(item).build(),output.getAbsolutePath());}catch(Exception e){transformer=null;output.delete();message(e.getMessage());}
    }
    /** Gives a clip a new title, which shows in the vault and its group. */
    private void renameClip(Vault.Clip clip){
        EditText name=new EditText(this);name.setSingleLine(true);name.setText(clip.title());
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(60)});
        LinearLayout sheet=card();sheet.addView(text("Rename clip",16,INK,true));gap(sheet,8);sheet.addView(name);
        new AlertDialog.Builder(this).setView(sheet).setNegativeButton("Cancel",null).setPositiveButton("Rename",(d,w)->{
            String title=name.getText().toString().trim();
            if(title.isEmpty()){message("A clip needs a title.");return;}
            try{vault.rename(clip,title);var renamed=new Vault.Clip(clip.id(),clip.source(),title,clip.creator(),clip.created(),clip.duration(),clip.reason());clipScreen(renamed);}
            catch(Exception e){message("Couldn't rename the clip: "+e.getMessage());}
        }).show();
    }
    private void suggest(){
        if(liveMode||monitor!=null){message("Title suggestions work with a normal video.");return;}
        if(source==null){message("Choose a video first.");return;}
        if(transcriptionThread!=null||transformer!=null){message("Wait for the current operation to finish.");return;}
        SpeechModels.Spec model=selectedModel;
        if(model==null||!SpeechModels.installed(this,model)){model=null;for(SpeechModels.Spec spec:SpeechModels.ALL)if(SpeechModels.installed(this,spec)){model=spec;break;}}
        if(model==null){message("Download a speech model in AI Models & Tools first.");return;}
        long total=sourceDuration;
        if(total<=0){try(android.media.MediaMetadataRetriever reader=new android.media.MediaMetadataRetriever()){reader.setDataSource(this,source);total=Long.parseLong(reader.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));}catch(Exception ignored){}}
        if(total<=0){message("This video has no readable duration.");return;}
        long end=Math.min(120000,total);
        int generation=exportGeneration;Uri input=source;SpeechModels.Spec chosen=model;
        if(status!=null)status.setText("Listening to the first minute… Keep the app open.");
        transcriptionThread=new Thread(()->{try{
            List<Highlight.Word> words=Transcription.recognize(getApplicationContext(),input,chosen,0,end);
            List<Highlight.Word> shaped=romanizeHindi?Hinglish.romanize(words):words;
            Suggest.Suggestion suggestion=Suggest.of(shaped);
            runOnUiThread(()->{if(generation!=exportGeneration)return;transcriptionThread=null;if(status!=null)status.setText("");if(shaped.isEmpty())message("No speech was recognized in the first minute, so there is nothing to draw a title from.");else showSuggestion(suggestion);});
        }catch(Exception e){runOnUiThread(()->{if(generation!=exportGeneration)return;transcriptionThread=null;if(status!=null)status.setText("");message("Couldn't listen to this video: "+e.getMessage());});}},"suggest");
        transcriptionThread.start();
    }
    private void showSuggestion(Suggest.Suggestion suggestion){
        String tags=Suggest.hashtags(suggestion);
        new AlertDialog.Builder(this).setTitle(suggestion.title()).setMessage(tags+"\n\nUse it as the hook header, or copy the hashtags for your post.").setNeutralButton("Copy hashtags",(d,w)->{
            android.content.ClipboardManager board=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            board.setPrimaryClip(android.content.ClipData.newPlainText("Hashtags",tags));
            message("Hashtags copied.");
        }).setNegativeButton("Cancel",null).setPositiveButton("Use as hook",(d,w)->{hookText=suggestion.title();home();}).show();
    }
    /** A stand-in for a rewarded ad: fifteen seconds, then the watermark comes off for the session. */
    private void adScreen(){
        adScreen(()->{
            watermarkRemoved=true;watermarkOn=false;
            getSharedPreferences("settings",MODE_PRIVATE).edit().putBoolean("watermark",false).apply();
            home();
            message("The watermark is off for every clip until the app closes.");
        });
    }
    /** A stand-in for a rewarded ad: fifteen seconds, then the reward runs. */
    private void adScreen(Runnable reward){
        if(adPlaying)return;
        adPlaying=true;
        adReward=reward;
        root=column();root.setBackgroundColor(0xff111827);setContentView(root);
        LinearLayout bar=row();bar.setPadding(dp(16),dp(14),dp(16),dp(14));bar.addView(text("AD BREAK",13,Color.WHITE,true));
        TextView close=text("✕",18,Color.WHITE,false);close.setGravity(Gravity.RIGHT);close.setClickable(true);close.setOnClickListener(v->{adPlaying=false;home();});
        bar.addView(close,new LinearLayout.LayoutParams(0,-2,1));root.addView(bar);
        LinearLayout center=column();center.setGravity(Gravity.CENTER);
        root.addView(center,new LinearLayout.LayoutParams(-1,0,1));
        center.addView(text("Rewarded ad",24,Color.WHITE,true));gap(center,10);
        TextView countdown=text(Ads.countdown(0),16,0xffD7D2F2,false);center.addView(countdown);gap(center,10);
            TextView note=text("No ad network is included in this build: this 15-second screen stands in for the ad.",14,0xff9AA3B2,false);
        note.setGravity(Gravity.CENTER);center.addView(note);gap(center,18);
        Button finish=button("Watching…",()->{});
        finish.setEnabled(false);
        center.addView(finish,new LinearLayout.LayoutParams(-1,dp(50)));
        final int[] elapsed={0};
        finish.setOnClickListener(v->{
            if(!Ads.skippable(elapsed[0]))return;
            adPlaying=false;
            Runnable done=adReward;adReward=null;
            if(done!=null)done.run();
        });
        new Thread(()->{
            for(int second=1;second<=Ads.SECONDS&&adPlaying;second++){
                try{Thread.sleep(1000);}catch(InterruptedException stopped){return;}
                int now=second;
                runOnUiThread(()->{
                    if(!adPlaying)return;
                    elapsed[0]=now;
                    countdown.setText(Ads.countdown(now));
                    finish.setText(Ads.skippable(now)?"Claim the reward":"Watching…");
                    finish.setEnabled(Ads.skippable(now));
                });
            }
        },"ad-timer").start();
    }
    private void gameScreen(){
        if(activeGame!=null){activeGame.stop();activeGame=null;}
        base("Peak Hunt",true);
        body.addView(text("Tap when the moving marker crosses the glowing zone. Eight rounds, and the marker speeds up each time. It trains the same eye for a video's best moment.",15,MUTED,false));gap(body,12);
        TextView roundInfo=text("Round 1 of "+MiniGame.ROUNDS+"   •   Score 0",15,INK,true);body.addView(roundInfo);gap(body,10);
        MiniGame game=new MiniGame(this,new MiniGame.Listener(){
            @Override public void onRound(int score,int round,boolean hit){roundInfo.setText("Round "+Math.min(round,MiniGame.ROUNDS)+" of "+MiniGame.ROUNDS+"   •   Score "+score+(hit?"   •   Hit":"   •   Miss"));}
            @Override public void onFinished(int score){
                int best=getSharedPreferences("minigame",MODE_PRIVATE).getInt("best",0);
                boolean record=score>best;
                if(record){best=score;getSharedPreferences("minigame",MODE_PRIVATE).edit().putInt("best",best).apply();}
                roundInfo.setText("Score "+score+"   •   Best "+best);
                new AlertDialog.Builder(MainActivity.this).setMessage("You scored "+score+" points."+(record&&score>0?" New best!":"")+"\n\nPlay again?").setNegativeButton("Done",(d,w)->home()).setPositiveButton("Play again",(d,w)->gameScreen()).show();
            }
        });
        activeGame=game;
        body.addView(game,new LinearLayout.LayoutParams(-1,dp(340)));gap(body,10);
        body.addView(button("Restart",this::gameScreen));
    }
    private void models(){base("AI Models & Tools",true);body.addView(text("Offline Caption Engine",20,INK,true));gap(body,8);body.addView(text("Download a speech model for on-device captions. Choose the model that matches the spoken language.",15,MUTED,false));gap(body,16);
        for(SpeechModels.Spec spec:SpeechModels.ALL){LinearLayout c=card();c.addView(text(spec.name(),16,INK,true));gap(c,8);c.addView(text("Download size: ~"+spec.size(),14,MUTED,false));gap(c,8);c.addView(text(spec.detail(),14,MUTED,false));gap(c,12);Button download=button(SpeechModels.installed(this,spec)?"Downloaded":"Download (~"+spec.size()+")",()->{});download.setEnabled(!SpeechModels.installed(this,spec));download.setOnClickListener(v->{download.setEnabled(false);new Thread(()->{try{SpeechModels.install(this,spec,p->runOnUiThread(()->download.setText("Downloading… "+p+"%")));runOnUiThread(()->download.setText("Downloaded"));}catch(Exception e){runOnUiThread(()->{download.setText("Retry download");download.setEnabled(true);message("Model download failed: "+e.getMessage());});}}).start();});c.addView(download);body.addView(c);gap(body,12);}
    }
    private void message(String s){new AlertDialog.Builder(this).setMessage(s).setPositiveButton("OK",null).show();}
    private java.io.File draftFile(){return new java.io.File(getFilesDir(),"draft.txt");}
    private void saveDraft(){
        if(batchDone!=null||batchSource==null||picks==null||picks.isEmpty())return;
        try{
            Draft.Job job=new Draft.Job(batchSource.toString(),batchTitle,batchId,batchTitle,hookText,requestedSeconds,pendingCount,clipIndex,captionsEnabled,selectedStyle,romanizeHindi,blurBackground,selectedModel==null?"":selectedModel.name(),new ArrayList<>(picks));
            Draft.save(draftFile(),job);draft=job;
        }catch(Exception ignored){
            // A draft that cannot be written never stops the export.
        }
    }
    private void resumeDraft(){
        Draft.Job job=draft;
        if(job==null)return;
        if(transcriptionThread!=null||transformer!=null||monitor!=null){message("Wait for the current operation to finish.");return;}
        Uri input=Uri.parse(job.source());boolean readable=false;
        try{
            if("file".equals(input.getScheme()))readable=new java.io.File(input.getPath()).isFile();
            else try(var asset=getContentResolver().openAssetFileDescriptor(input,"r")){readable=asset!=null;}
        }catch(Exception error){readable=false;}
        if(!readable){message("The saved video can't be opened any more, so the job was removed. Choose the video again to start over.");Draft.clear(draftFile());draft=null;home();return;}
        long duration;
        try(android.media.MediaMetadataRetriever reader=new android.media.MediaMetadataRetriever()){
            reader.setDataSource(this,input);
            duration=Long.parseLong(reader.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
        }catch(Exception error){message("Couldn't read the saved video.");return;}
        if(duration<=0){message("The saved video has no readable duration.");return;}
        selectedModel=null;for(SpeechModels.Spec spec:SpeechModels.ALL)if(spec.name().equals(job.model()))selectedModel=spec;
        if(job.captions()&&(selectedModel==null||!SpeechModels.installed(this,selectedModel))){message("Download the saved speech model in AI Models & Tools first, or discard the job.");return;}
        source=input;title=job.title();batchId=job.batchId();batchTitle=job.batchTitle();hookText=job.hook();requestedSeconds=job.seconds();pendingCount=job.total();picks=new ArrayList<>(job.picks());clipIndex=Math.min(job.next(),picks.size());
        captionsEnabled=job.captions();selectedStyle=job.style();romanizeHindi=job.romanize();blurBackground=job.blur();sourceDuration=duration;batchSource=source;
        hookBitmap=hookText.isEmpty()?null:makeHookBitmap(hookText);
        exportGeneration++;batchDone=null;batchFailed=null;
        exportNext();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==1&&result==RESULT_OK&&data!=null&&data.getData()!=null){source=data.getData();try{getContentResolver().takePersistableUriPermission(source,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}try(var cursor=getContentResolver().query(source,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(cursor!=null&&cursor.moveToFirst())title=cursor.getString(0);}home();}
        if(request==2&&result==RESULT_OK&&data!=null&&data.getData()!=null){Uri logo=data.getData();watermarkLogo=logo.toString();try{getContentResolver().takePersistableUriPermission(logo,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}getSharedPreferences("settings",MODE_PRIVATE).edit().putString("watermarkLogo",watermarkLogo).apply();home();}}
    private void cancelExport(){exportGeneration++;if(downloadProcess!=null){com.yausername.youtubedl_android.YoutubeDL.getInstance().destroyProcessById(downloadProcess);downloadProcess=null;}if(transcriptionThread!=null){transcriptionThread.interrupt();transcriptionThread=null;}if(transformer!=null){transformer.cancel();transformer=null;}if(activeOutput!=null)activeOutput.delete();activeOutput=null;hookBitmap=null;Draft.clear(draftFile());draft=null;home();}
    @Override public void onBackPressed(){
        if(monitor!=null){if(!liveStopped)new AlertDialog.Builder(this).setMessage("Stop monitoring? Clips for spikes already found will still be cut.").setNegativeButton("Keep monitoring",null).setPositiveButton("Stop",(d,w)->stopLive()).show();else new AlertDialog.Builder(this).setMessage("Cancel the clips still being cut? Saved clips stay in the vault.").setNegativeButton("Keep working",null).setPositiveButton("Cancel clips",(d,w)->abortLive()).show();return;}
        if(transformer!=null||transcriptionThread!=null){new AlertDialog.Builder(this).setMessage("Clip creation is still running. Cancel it?").setNegativeButton("Keep working",null).setPositiveButton("Cancel",(d,w)->cancelExport()).show();}else home();}
    @Override protected void onDestroy(){exportGeneration++;LiveMonitor live=monitor;monitor=null;if(live!=null)live.stop(null,false);Process cut=liveCutProcess;if(cut!=null)cut.destroy();if(liveFolder!=null)SpeechModels.clear(liveFolder);SpeechModels.clear(new java.io.File(getCacheDir(),LiveMonitor.SEGMENTS));if(downloadProcess!=null)com.yausername.youtubedl_android.YoutubeDL.getInstance().destroyProcessById(downloadProcess);if(transcriptionThread!=null)transcriptionThread.interrupt();if(transformer!=null)transformer.cancel();if(activeOutput!=null)activeOutput.delete();super.onDestroy();}
}
