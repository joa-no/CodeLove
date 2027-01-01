// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import static org.love2d.android.Workspace.*;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.util.*;

/** Native editor chrome over the isolated Menori SDL viewport. */
final class Scene3dEditor implements AutoCloseable {
    private static final int TEXTURE_REQUEST=7401;
    private static final int SELECT=0,MOVE=Scene3dGizmoMath.MOVE,ROTATE=Scene3dGizmoMath.ROTATE,
            SCALE=Scene3dGizmoMath.SCALE,ORBIT=4,PAN=5;
    private static final int HISTORY_LIMIT=16;
    private record Revision(Scene3dDocument doc,long number,String selected){}
    private final GameActivity activity;
    private final Context locale;
    private final Scene3dFile file;
    final Scene3dRuntime runtime;
    private Scene3dDocument doc;
    private String selected,textureTarget;
    private final ArrayDeque<Revision> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
    private long revision,nextRevision,savedRevision;
    private final float[] camera={.65f,.38f,6f,0,.5f,0},view={0,0,1,1};
    private int tool=SELECT;
    private boolean busy,closed,scheduled,dragging,gestureChanged,pinching;
    private float lastX,lastY,downX,downY;
    private ViewGroup host;
    private LinearLayout page,objectRows,transformBody,materialBody;
    private FrameLayout viewport;
    private Scene3dGizmoView gizmo;
    private ScrollView inspector;
    private TextView title,textureText;
    private ImageView texturePreview;
    private View undoButton,redoButton,saveButton,exportButton,deleteButton,panelButton;
    private final View[] tools=new View[6];
    private final TextView[][] fields=new TextView[3][3];
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Runnable exit;
    private Bitmap thumbnail;
    private final Runnable publish=this::publishState;
    private void publishState(){
        scheduled=false;
        if(closed)return;
        try{runtime.state(doc,selected,view,camera,COLOR_FOLDER,COLOR_OUTER,tool,gizmo==null?"false":gizmo.snapshot());}
        catch(IOException|RuntimeException e){android.util.Log.e("CodeLove3D","Cannot update renderer",e);}
    }
    Scene3dEditor(GameActivity activity,Intent intent)throws IOException{
        this.activity=activity;locale=CodeLoveLocale.wrap(activity);
        file=new Scene3dFile(activity,intent);doc=file.document;
        if(!file.exists()){
            Scene3dDocument.Item i=new Scene3dDocument.Item(Scene3dDocument.Shape.BOX,l(R.string.s3_box));
            i.position[1]=.5f;doc.items.add(i);savedRevision=-1;
        }
        if(!doc.items.isEmpty())selected=doc.items.get(0).id;
        runtime=new Scene3dRuntime(activity);
        try{runtime.state(doc,selected,view,camera,COLOR_FOLDER,COLOR_OUTER,tool,"false");}
        catch(IOException|RuntimeException e){runtime.close();throw e;}
    }
    private String l(int id,Object...args){return locale.getString(id,args);}
    private int dp(float n){return CodeLoveDialogHeader.dp(activity,n);}
    private LinearLayout box(boolean vertical){
        LinearLayout v=new LinearLayout(locale);v.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    private TextView text(String value,int sp,boolean bold){
        TextView t=new TextView(locale);t.setText(value);t.setTextSize(sp);t.setTextColor(COLOR_TEXT);
        t.setGravity(Gravity.CENTER_VERTICAL);t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);return t;
    }
    private View icon(int kind,int label,Runnable action){
        FrameLayout b=new FrameLayout(locale);b.setContentDescription(l(label));b.setTooltipText(l(label));
        b.setBackground(CodeLoveModal.background(activity,COLOR_FIELD,9,false));
        b.addView(new WorkspaceIconView(locale,kind,COLOR_TEXT),new FrameLayout.LayoutParams(dp(22),dp(22),Gravity.CENTER));
        b.setOnClickListener(v->{if(!busy&&!closed)action.run();});return b;
    }
    private void tint(View b,boolean active){
        if(b==null)return;
        b.setBackground(CodeLoveModal.background(activity,active?actionBackground(COLOR_FOLDER):COLOR_FIELD,9,active));
        ((WorkspaceIconView)((FrameLayout)b).getChildAt(0)).setAppearanceColor(active?actionText(COLOR_FOLDER):COLOR_TEXT);
    }
    private void headerButton(LinearLayout row,View b){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(42),dp(42));p.leftMargin=dp(5);row.addView(b,p);
    }
    private TextView action(String name,Runnable r){
        TextView v=CodeLoveModal.button(activity,name,false);v.setSingleLine(true);v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        v.setOnClickListener(w->{if(!busy&&!closed)r.run();});return v;
    }
    void attach(ViewGroup host,Runnable exit){
        this.host=host;this.exit=exit;
        page=box(true);page.setGravity(Gravity.TOP);page.setFocusableInTouchMode(true);
        page.setPadding(dp(6),dp(4),dp(6),dp(6));
        host.addView(page,new RelativeLayout.LayoutParams(-1,-1));
        LinearLayout header=box(false);header.setPadding(dp(4),0,dp(4),0);
        header.setBackgroundColor(COLOR_OUTER);page.addView(header,new LinearLayout.LayoutParams(-1,dp(52)));
        headerButton(header,icon(WorkspaceIconView.BACK,R.string.cl_back_to_codelove,this::requestClose));
        TextView heading=text(l(R.string.s3_editor),17,true);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-2,-1);hp.leftMargin=dp(8);header.addView(heading,hp);
        title=text("",13,false);title.setTextColor(COLOR_MUTED);
        LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,-1,1);tp.leftMargin=dp(10);header.addView(title,tp);
        panelButton=icon(WorkspaceIconView.S3_PANEL,R.string.px_panel,this::toggleInspector);
        headerButton(header,panelButton);panelButton.setSelected(true);tint(panelButton,true);
        undoButton=icon(WorkspaceIconView.UNDO,R.string.cl_editor_undo,()->history(false));headerButton(header,undoButton);
        redoButton=icon(WorkspaceIconView.REDO,R.string.cl_editor_redo,()->history(true));headerButton(header,redoButton);
        saveButton=icon(WorkspaceIconView.SAVE,R.string.s3_save,this::save);headerButton(header,saveButton);
        exportButton=icon(WorkspaceIconView.S3_EXPORT,R.string.s3_export,this::export);headerButton(header,exportButton);
        LinearLayout content=box(false);content.setGravity(Gravity.TOP);page.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        viewport=new FrameLayout(locale);
        LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(0,-1,1);vp.rightMargin=dp(6);content.addView(viewport,vp);
        gizmo=new Scene3dGizmoView(locale);gizmo.setContentDescription(l(R.string.s3_viewport));viewport.addView(gizmo,new FrameLayout.LayoutParams(-1,-1));
        installGestures(gizmo);
        LinearLayout bar=box(true);bar.setGravity(Gravity.TOP);bar.setPadding(dp(5),dp(5),dp(5),dp(5));
        bar.setBackground(CodeLoveModal.background(activity,COLOR_PANEL,10,true));
        ScrollView toolScroll=new ScrollView(locale);
        toolScroll.setVerticalScrollBarEnabled(false);
        toolScroll.addView(bar,new ScrollView.LayoutParams(-1,-2));
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(dp(52),-2,Gravity.TOP|Gravity.LEFT);bp.setMargins(dp(7),dp(7),0,dp(7));viewport.addView(toolScroll,bp);
        int[] kinds={WorkspaceIconView.S3_SELECT,WorkspaceIconView.S3_MOVE,WorkspaceIconView.S3_ROTATE,WorkspaceIconView.S3_SCALE};
        int[] names={R.string.s3_select,R.string.s3_move,R.string.s3_rotate,R.string.s3_scale};
        for(int i=0;i<4;i++){final int index=i;tools[i]=icon(kinds[i],names[i],()->setTool(index));addTool(bar,tools[i]);}
        addTool(bar,icon(WorkspaceIconView.PLUS,R.string.s3_add,this::addObject));
        deleteButton=icon(WorkspaceIconView.NODE_DELETE,R.string.cl_delete,this::deleteSelected);
        addTool(bar,deleteButton);
        LinearLayout cameras=box(false);
        cameras.setPadding(dp(3),dp(3),dp(3),dp(3));cameras.setBackground(CodeLoveModal.background(activity,COLOR_PANEL,10,true));
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT);cp.setMargins(0,0,dp(8),dp(8));viewport.addView(cameras,cp);
        tools[ORBIT]=icon(WorkspaceIconView.S3_ORBIT,R.string.s3_orbit,()->setTool(ORBIT));headerButton(cameras,tools[ORBIT]);
        tools[PAN]=icon(WorkspaceIconView.S3_HAND,R.string.s3_pan,()->setTool(PAN));headerButton(cameras,tools[PAN]);
        headerButton(cameras,icon(WorkspaceIconView.SEARCH,R.string.s3_frame,this::frameSelection));
        inspector=new ScrollView(locale);inspector.setFillViewport(false);
        inspector.setBackgroundColor(COLOR_OUTER);
        content.addView(inspector,new LinearLayout.LayoutParams(inspectorWidth(),-1));
        LinearLayout panels=box(true);panels.setGravity(Gravity.TOP);inspector.addView(panels,new ScrollView.LayoutParams(-1,-2));
        objectRows=section(panels,R.string.s3_scene);
        transformBody=section(panels,R.string.s3_transform);buildTransforms();
        materialBody=section(panels,R.string.s3_material);buildMaterial();
        viewport.addOnLayoutChangeListener((v,a,b,c,d,e,f,h,i)->measureViewport());
        host.addOnLayoutChangeListener((v,a,b,c,d,e,f,h,i)->{
            if(closed)return;int width=inspectorWidth();
            if(inspector.getLayoutParams().width!=width){inspector.getLayoutParams().width=width;inspector.requestLayout();}
            viewport.post(this::measureViewport);
        });
        page.post(()->{measureViewport();refresh();});
    }
    private int inspectorWidth(){
        return Math.max(dp(212),Math.min(dp(288),Math.round(host.getWidth()*.26f)));
    }
    private void toggleInspector(){
        boolean show=inspector.getVisibility()!=View.VISIBLE;
        inspector.setVisibility(show?View.VISIBLE:View.GONE);
        LinearLayout.LayoutParams params=(LinearLayout.LayoutParams)viewport.getLayoutParams();
        params.rightMargin=show?dp(6):0;
        viewport.setLayoutParams(params);
        panelButton.setSelected(show);tint(panelButton,show);
    }
    private void addTool(LinearLayout bar,View b){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(42),dp(42));p.bottomMargin=dp(4);bar.addView(b,p);
    }
    private LinearLayout section(LinearLayout parent,int name){
        LinearLayout card=box(true);card.setGravity(Gravity.TOP);card.setPadding(dp(7),dp(5),dp(7),dp(7));
        card.setBackground(CodeLoveModal.background(activity,COLOR_PANEL,10,true));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(7);parent.addView(card,p);
        LinearLayout h=box(false);TextView label=text(l(name),16,true);h.addView(label,new LinearLayout.LayoutParams(0,dp(32),1));
        WorkspaceIconView arrow=new WorkspaceIconView(locale,WorkspaceIconView.CHEVRON_DOWN,COLOR_MUTED);
        h.addView(arrow,new LinearLayout.LayoutParams(dp(20),dp(20)));card.addView(h);
        LinearLayout body=box(true);body.setGravity(Gravity.TOP);card.addView(body,new LinearLayout.LayoutParams(-1,-2));
        h.setOnClickListener(v->{boolean open=body.getVisibility()==View.VISIBLE;body.setVisibility(open?View.GONE:View.VISIBLE);arrow.setKind(open?WorkspaceIconView.CHEVRON_RIGHT:WorkspaceIconView.CHEVRON_DOWN);});
        return body;
    }
    private void buildTransforms(){
        transformBody.setMotionEventSplittingEnabled(false);
        int[] labels={R.string.s3_position,R.string.s3_rotation,R.string.s3_scale};
        int[] axes={0xffff626d,0xff64d97c,0xff6b9bff};
        for(int group=0;group<3;group++){
            transformBody.addView(text(l(labels[group]),13,false),new LinearLayout.LayoutParams(-1,dp(23)));
            LinearLayout row=box(false);row.setMotionEventSplittingEnabled(false);
            transformBody.addView(row,new LinearLayout.LayoutParams(-1,dp(41)));
            for(int axis=0;axis<3;axis++){
                final int a=axis,k=group;
                LinearLayout cell=box(false);cell.setMotionEventSplittingEnabled(false);cell.setPadding(dp(4),0,dp(3),0);
                cell.setBackground(CodeLoveModal.background(activity,COLOR_FIELD,7,true));
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1);if(axis>0)p.leftMargin=dp(4);row.addView(cell,p);
                TextView x=text(new String[]{"X","Y","Z"}[axis],12,true);x.setTextColor(axes[axis]);cell.addView(x);
                TextView field=text("",13,false);fields[group][axis]=field;
                field.setHorizontallyScrolling(false);
                field.setAutoSizeTextTypeUniformWithConfiguration(9,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
                field.setPadding(dp(3),0,0,0);
                String label=l(labels[group])+" "+"XYZ".charAt(axis);
                cell.addView(field,new LinearLayout.LayoutParams(0,-1,1));
                cell.setOnClickListener(v->editTransform(k,a,label));
                cell.setOnTouchListener(new TransformScrub(k,a,field));
                cell.setFocusable(true);
                x.setContentDescription(label);
            }
        }
    }
    /** Horizontal scrub follows the same tap-to-type convention as the Node Editor. */
    private final class TransformScrub implements View.OnTouchListener {
        private final int group,axis;
        private final TextView field;
        private final int slop=ViewConfiguration.get(locale).getScaledTouchSlop();
        private View source;
        private Scene3dDocument.Item target;
        private float downX,downY,initial;
        private boolean dragging,changed;

        TransformScrub(int group,int axis,TextView field){this.group=group;this.axis=axis;this.field=field;}
        private void release(){
            if(source!=null)source.getParent().requestDisallowInterceptTouchEvent(false);
            source=null;target=null;dragging=changed=false;
        }
        @Override public boolean onTouch(View v,MotionEvent event){
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                if(source!=null)release();
                if(closed||busy||!field.isEnabled()||item()==null)return true;
                source=v;target=item();downX=event.getRawX();downY=event.getRawY();
                return true;
            }
            if(source==null)return true;
            if(source!=v)return true;
            if(closed||busy||item()!=target){release();return true;}
            float dx=event.getRawX()-downX,dy=event.getRawY()-downY;
            switch(action){
                case MotionEvent.ACTION_MOVE:
                    if(!dragging&&Math.abs(dx)>slop&&Math.abs(dx)>Math.abs(dy)){
                        initial=values(target,group)[axis];dragging=true;
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    if(dragging){
                        double travel=Math.copySign(Math.max(0,Math.abs(dx)-slop),dx)/activity.getResources().getDisplayMetrics().density;
                        float next=Scene3dDocument.scrubValue(group,initial,travel);
                        if(next!=values(target,group)[axis]){
                            if(!changed){beginChange();markTransformChanged();changed=true;}
                            values(target,group)[axis]=next;
                            updateTransformFields(target,group);schedule();
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    boolean tap=!dragging&&Math.abs(dx)<=slop&&Math.abs(dy)<=slop;
                    release();
                    if(tap)v.performClick();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                case MotionEvent.ACTION_POINTER_DOWN:
                    release();return true;
                default:return true;
            }
        }
    }

    private void buildMaterial(){
        LinearLayout row=box(false);materialBody.addView(row,new LinearLayout.LayoutParams(-1,dp(47)));
        texturePreview=new ImageView(locale);texturePreview.setScaleType(ImageView.ScaleType.CENTER_CROP);texturePreview.setBackground(CodeLoveModal.background(activity,COLOR_FIELD,6,true));
        row.addView(texturePreview,new LinearLayout.LayoutParams(dp(42),dp(42)));
        textureText=text("",12,false);LinearLayout.LayoutParams name=new LinearLayout.LayoutParams(0,-1,1);name.leftMargin=dp(7);row.addView(textureText,name);
        row.addView(icon(WorkspaceIconView.IMAGE,R.string.s3_texture,this::chooseTexture),new LinearLayout.LayoutParams(dp(40),dp(40)));
        row.addView(icon(WorkspaceIconView.CLOSE,R.string.s3_remove_texture,this::removeTexture),new LinearLayout.LayoutParams(dp(36),dp(40)));
        TextView color=action(l(R.string.s3_color),this::chooseColor);materialBody.addView(color,new LinearLayout.LayoutParams(-1,dp(38)));
    }
    private void measureViewport(){
        if(closed||host==null||host.getWidth()==0||host.getHeight()==0||viewport.getWidth()==0||viewport.getHeight()==0)return;
        int[] a=new int[2],b=new int[2];viewport.getLocationOnScreen(a);host.getLocationOnScreen(b);
        view[0]=(a[0]-b[0])/(float)host.getWidth();view[1]=(a[1]-b[1])/(float)host.getHeight();
        view[2]=viewport.getWidth()/(float)host.getWidth();view[3]=viewport.getHeight()/(float)host.getHeight();schedule();
    }
    private void schedule(){
        if(!closed&&gizmo!=null)gizmo.update(item(),camera,tool);
        if(!closed&&!scheduled){scheduled=true;if(page!=null)page.postOnAnimation(publish);else handler.post(publish);}
    }
    private Scene3dDocument.Item item(){return doc.find(selected);}
    private void select(String id){
        if(closed||busy)return;selected=id;refresh();
    }
    private void setTool(int value){tool=value;refresh();}
    private void refresh(){
        if(closed||page==null)return;
        title.setText(file.path.getName()+(revision!=savedRevision?" •":""));
        undoButton.setAlpha(undo.isEmpty()?.4f:1);redoButton.setAlpha(redo.isEmpty()?.4f:1);
        tint(saveButton,revision!=savedRevision);tint(exportButton,false);
        for(int i=0;i<tools.length;i++)tint(tools[i],tool==i);
        objectRows.removeAllViews();
        for(Scene3dDocument.Item i:doc.items){
            LinearLayout row=box(false);boolean active=i.id.equals(selected);
            row.setPadding(dp(7),0,dp(3),0);
            row.setBackground(CodeLoveModal.background(activity,active?actionBackground(COLOR_FOLDER):COLOR_FIELD,7,active));
            WorkspaceIconView shape=new WorkspaceIconView(locale,shapeIcon(i.shape),active?COLOR_FOLDER:COLOR_TEXT);
            row.addView(shape,new LinearLayout.LayoutParams(dp(20),dp(20)));
            TextView name=text(i.name,13,false);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(0,-1,1);np.leftMargin=dp(7);row.addView(name,np);
            row.addView(icon(i.visible?WorkspaceIconView.S3_EYE:WorkspaceIconView.S3_EYE_OFF,R.string.s3_visibility,()->{beginChange();i.visible=!i.visible;refresh();}),new LinearLayout.LayoutParams(dp(32),dp(32)));
            row.setOnClickListener(v->select(i.id));
            row.setOnLongClickListener(v->{select(i.id);itemMenu();return true;});
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(36));p.bottomMargin=dp(4);objectRows.addView(row,p);
        }
        if(doc.items.isEmpty())objectRows.addView(text(l(R.string.s3_empty),13,false),new LinearLayout.LayoutParams(-1,dp(36)));
        Scene3dDocument.Item item=item();
        deleteButton.setEnabled(item!=null);
        deleteButton.setAlpha(item==null?.4f:1f);
        for(int k=0;k<3;k++)for(int a=0;a<3;a++){
            TextView f=fields[k][a];f.setEnabled(item!=null&&!busy);
            f.setText(item==null?"":number(values(item,k)[a]));
        }
        textureText.setText(item==null||item.texture.length==0?l(R.string.s3_no_texture):item.textureName);
        if(thumbnail!=null){texturePreview.setImageDrawable(null);thumbnail.recycle();thumbnail=null;}
        if(item!=null&&item.texture.length>0){
            BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=8;
            thumbnail=BitmapFactory.decodeByteArray(item.texture,0,item.texture.length,o);
            texturePreview.setImageBitmap(thumbnail);
        }else texturePreview.setImageDrawable(null);
        schedule();
    }
    private static int shapeIcon(Scene3dDocument.Shape type){
        return switch(type){case BOX->WorkspaceIconView.S3_BOX;case SPHERE->WorkspaceIconView.S3_SPHERE;
            case CYLINDER->WorkspaceIconView.S3_CYLINDER;case PLANE->WorkspaceIconView.S3_PLANE;};
    }
    private static float[] values(Scene3dDocument.Item i,int k){return k==0?i.position:k==1?i.rotation:i.scale;}
    private static String number(float f){return String.format(Locale.ROOT,"%.2f",f);}
    private void editTransform(int group,int axis,String label){
        Scene3dDocument.Item target=item();
        if(target==null||busy||closed)return;
        LinearLayout body=box(true);
        body.setPadding(dp(12),dp(4),dp(12),dp(12));
        body.setBackground(CodeLoveModal.background(activity,COLOR_PANEL,14,true));
        CodeLoveDialogHeader header=new CodeLoveDialogHeader(locale,label,R.string.cl_cancel,
                WorkspaceIconView.CHECK,android.R.string.ok,false);
        body.addView(header);
        EditText input=new CodeLoveEditText(locale);
        input.setSingleLine(true);input.setTextSize(17);input.setTextColor(COLOR_TEXT);
        input.setBackground(CodeLoveModal.background(activity,COLOR_FIELD,8,true));
        input.setPadding(dp(12),0,dp(12),0);input.setContentDescription(label);
        input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_EXTRACT_UI|EditorInfo.IME_FLAG_NO_FULLSCREEN);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(64)});
        float initial=values(target,group)[axis];
        input.setText(new java.math.BigDecimal(Float.toString(initial)).stripTrailingZeros().toPlainString());
        body.addView(input,new LinearLayout.LayoutParams(-1,dp(46)));
        Dialog dialog=CodeLoveModal.show(activity,body);
        header.close.setOnClickListener(v->dialog.dismiss());
        header.primary.setOnClickListener(v->{
            if(closed||busy||target!=item()){dialog.dismiss();return;}
            float value;
            try{value=Float.parseFloat(input.getText().toString().replace(',','.'));}
            catch(NumberFormatException invalid){input.setError(l(R.string.cl_node_invalid_number));return;}
            if(!Scene3dDocument.validValue(group,value)){
                input.setError(group==2?"0.01 … 100":group==1?"−36000 … 36000":"−1000 … 1000");return;
            }
            if(initial!=value){
                beginChange();values(target,group)[axis]=value;markTransformChanged();
                updateTransformFields(target,group);schedule();
            }
            dialog.dismiss();
        });
        input.setOnEditorActionListener((v,id,event)->{
            if(id!=EditorInfo.IME_ACTION_DONE)return false;
            header.primary.performClick();return true;
        });
        input.requestFocus();input.selectAll();
        Window window=dialog.getWindow();
        if(window!=null)window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                |WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        input.post(()->{
            if(!dialog.isShowing())return;
            InputMethodManager im=(InputMethodManager)activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if(im!=null)im.showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);
        });
    }
    private Revision current(){return new Revision(doc.copy(),revision,selected);}
    private void markTransformChanged(){
        title.setText(file.path.getName()+" •");tint(saveButton,true);
        undoButton.setAlpha(1);redoButton.setAlpha(.4f);
    }
    private void beginChange(){
        undo.addLast(current());while(undo.size()>HISTORY_LIMIT)undo.removeFirst();
        redo.clear();revision=++nextRevision;
    }
    private void history(boolean forward){
        ArrayDeque<Revision> from=forward?redo:undo,to=forward?undo:redo;if(from.isEmpty())return;
        to.addLast(current());Revision r=from.removeLast();doc=r.doc;revision=r.number;selected=r.selected;refresh();
    }
    private String shapeName(Scene3dDocument.Shape shape){
        return l(switch(shape){case BOX->R.string.s3_box;case SPHERE->R.string.s3_sphere;case CYLINDER->R.string.s3_cylinder;case PLANE->R.string.s3_plane;});
    }
    private Dialog selectDialog(int titleId,LinearLayout body){
        body.setPadding(dp(12),dp(6),dp(12),dp(12));body.setBackground(CodeLoveModal.background(activity,COLOR_PANEL,14,true));
        CodeLoveDialogHeader header=new CodeLoveDialogHeader(activity,l(titleId),R.string.cl_cancel,-1,0,false);
        body.addView(header,0);
        ScrollView scroll=new ScrollView(locale);scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        Dialog dialog=CodeLoveModal.show(activity,scroll);header.close.setOnClickListener(v->dialog.dismiss());return dialog;
    }
    private void addObject(){
        if(doc.items.size()>=Scene3dDocument.MAX_OBJECTS){notice(l(R.string.s3_limit));return;}
        LinearLayout b=box(true);Dialog dialog=selectDialog(R.string.s3_add,b);
        LinearLayout row=null;
        int index=0;
        for(Scene3dDocument.Shape shape:Scene3dDocument.Shape.values()){
            if(index%2==0){
                row=box(false);
                LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(76));
                line.topMargin=dp(8);b.addView(row,line);
            }
            LinearLayout tile=box(true);tile.setGravity(Gravity.CENTER);
            tile.setBackground(CodeLoveModal.background(activity,COLOR_FIELD,10,true));
            tile.addView(new WorkspaceIconView(locale,shapeIcon(shape),COLOR_FOLDER),
                    new LinearLayout.LayoutParams(dp(30),dp(30)));
            TextView name=text(shapeName(shape),14,true);name.setGravity(Gravity.CENTER);
            tile.addView(name,new LinearLayout.LayoutParams(-1,dp(26)));
            tile.setFocusable(true);
            tile.setOnClickListener(v->{
                dialog.dismiss();beginChange();
                Scene3dDocument.Item item=new Scene3dDocument.Item(shape,shapeName(shape)+" "+(doc.items.size()+1));
                Scene3dGizmoMath.place(doc,item,null,camera,viewport.getWidth(),viewport.getHeight());
                doc.items.add(item);selected=item.id;refresh();
            });
            LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-1,1);
            if(index++%2==1)cell.leftMargin=dp(8);
            row.addView(tile,cell);
        }
    }
    private void itemMenu(){
        Scene3dDocument.Item i=item();if(i==null)return;
        LinearLayout b=box(true);Dialog dialog=selectDialog(R.string.s3_scene,b);
        b.addView(action(l(R.string.s3_duplicate),()->{dialog.dismiss();if(doc.items.size()>=Scene3dDocument.MAX_OBJECTS){notice(l(R.string.s3_limit));return;}
            beginChange();Scene3dDocument.Item n=new Scene3dDocument.Item(i.shape,i.name+" 2");
            if(n.name.length()>80)n.name=n.name.substring(0,80);
            n.rotation=i.rotation.clone();n.scale=i.scale.clone();n.color=i.color;n.visible=i.visible;n.texture=i.texture;n.textureName=i.textureName;
            Scene3dGizmoMath.place(doc,n,i,camera,viewport.getWidth(),viewport.getHeight());
            doc.items.add(n);selected=n.id;refresh();}),new LinearLayout.LayoutParams(-1,dp(42)));
        b.addView(action(l(R.string.cl_delete),()->{dialog.dismiss();deleteSelected();}),new LinearLayout.LayoutParams(-1,dp(42)));
    }
    private void deleteSelected(){Scene3dDocument.Item i=item();if(i==null)return;beginChange();doc.items.remove(i);selected=doc.items.isEmpty()?null:doc.items.get(Math.max(0,doc.items.size()-1)).id;refresh();}
    private void chooseColor(){
        Scene3dDocument.Item i=item();if(i==null)return;
        LinearLayout b=box(true);Dialog dialog=selectDialog(R.string.s3_color,b);
        for(int c:new int[]{0xffffffff,0xffadafbd,0xffa78bfa,0xffdd745c,0xff7fc894,0xff65a8e6,0xffc9a46e}){
            TextView swatch=action(String.format("#%06X",c&0xffffff),()->{dialog.dismiss();beginChange();i.color=c;refresh();});
            swatch.setTextColor(c);b.addView(swatch,new LinearLayout.LayoutParams(-1,dp(37)));
        }
    }
    private void chooseTexture(){
        Scene3dDocument.Item i=item();if(i==null)return;textureTarget=i.id;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.setType("image/*");intent.addCategory(Intent.CATEGORY_OPENABLE);
        try{activity.startActivityForResult(intent,TEXTURE_REQUEST);}catch(RuntimeException e){textureTarget=null;notice(l(R.string.s3_texture_error));}
    }
    private void removeTexture(){
        Scene3dDocument.Item i=item();if(i==null||i.texture.length==0)return;beginChange();i.texture=new byte[0];i.textureName="";refresh();
    }
    boolean onActivityResult(int request,int result,Intent intent){
        if(request!=TEXTURE_REQUEST)return false;
        String target=textureTarget;textureTarget=null;
        if(result!=Activity.RESULT_OK||intent==null||intent.getData()==null||target==null||closed)return true;
        Uri uri=intent.getData();busy=true;
        new Thread(()->{
            try{
                byte[] png=readTexture(uri);String name=displayName(uri);
                activity.runOnUiThread(()->{
                    if(closed)return;busy=false;Scene3dDocument.Item i=doc.find(target);
                    if(i!=null){
                        Scene3dDocument copy=doc.copy();copy.find(target).texture=png;copy.find(target).textureName=name;
                        try{copy.encode();}catch(IOException e){notice(l(R.string.s3_texture_error));refresh();return;}
                        beginChange();i.texture=png;i.textureName=name;i.color=0xffffffff;selected=target;
                    }refresh();
                });
            }catch(IOException|RuntimeException e){activity.runOnUiThread(()->{if(!closed){busy=false;notice(l(R.string.s3_texture_error));refresh();}});}
        },"CodeLove-SceneTexture").start();return true;
    }
    private String displayName(Uri uri){
        try(android.database.Cursor c=activity.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0)){String name=c.getString(0);if(!name.isEmpty())return name.substring(0,Math.min(name.length(),200));}
        }catch(RuntimeException ignored){}return "texture.png";
    }
    private byte[] readTexture(Uri uri)throws IOException{
        ByteArrayOutputStream data=new ByteArrayOutputStream();byte[] buf=new byte[8192];
        try(InputStream in=activity.getContentResolver().openInputStream(uri)){
            if(in==null)throw new IOException("Missing texture");int n;while((n=in.read(buf))!=-1){if(data.size()+n>8*1024*1024)throw new IOException("Texture too large");data.write(buf,0,n);}
        }
        byte[] source=data.toByteArray();BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(source,0,source.length,o);
        if(o.outWidth<=0||o.outHeight<=0||o.outWidth>8192||o.outHeight>8192)throw new IOException("Invalid texture");
        o.inJustDecodeBounds=false;o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>1024)o.inSampleSize*=2;
        Bitmap b=BitmapFactory.decodeByteArray(source,0,source.length,o);if(b==null)throw new IOException("Texture decode");
        try{ByteArrayOutputStream out=new ByteArrayOutputStream();if(!b.compress(Bitmap.CompressFormat.PNG,100,out)||out.size()>Scene3dDocument.MAX_TEXTURE)throw new IOException("Texture too large");return out.toByteArray();}
        finally{b.recycle();}
    }
    private void notice(String message){CodeLoveNotice.show(activity,message);}
    private void save(){
        if(busy||revision==savedRevision)return;busy=true;Scene3dDocument snapshot=doc.copy();long saved=revision;
        new Thread(()->{
            try{file.save(snapshot);activity.runOnUiThread(()->{if(!closed){busy=false;savedRevision=saved;refresh();notice(l(R.string.s3_saved));}});}
            catch(IOException|RuntimeException e){android.util.Log.w("CodeLove3D","Scene save",e);activity.runOnUiThread(()->{if(!closed){busy=false;refresh();notice(l(R.string.s3_save_error));}});}
        },"CodeLove-SceneSave").start();
    }
    private void export(){
        if(busy)return;
        LinearLayout b=box(true);Dialog dialog=selectDialog(R.string.s3_export,b);
        b.addView(action(l(R.string.s3_export_scene),()->{dialog.dismiss();export(null);}),new LinearLayout.LayoutParams(-1,dp(42)));
        if(item()!=null)b.addView(action(l(R.string.s3_export_object),()->{dialog.dismiss();export(selected);}),new LinearLayout.LayoutParams(-1,dp(42)));
    }
    private void export(String only){
        if(busy)return;busy=true;Scene3dDocument snapshot=doc.copy();
        new Thread(()->{
            try{String name=file.export(snapshot,only);activity.runOnUiThread(()->{if(!closed){busy=false;refresh();notice(l(R.string.s3_exported,name));}});}
            catch(IOException|RuntimeException e){android.util.Log.w("CodeLove3D","GLB export",e);activity.runOnUiThread(()->{if(!closed){busy=false;refresh();notice(l(R.string.s3_export_error));}});}
        },"CodeLove-SceneExport").start();
    }
    void requestClose(){
        if(closed||busy)return;
        if(revision==savedRevision){exit.run();return;}
        CodeLoveModal.confirm(activity,l(R.string.s3_editor),l(R.string.s3_discard_warning),l(R.string.cl_node_discard_exit),l(R.string.cl_cancel),exit,()->{});
    }
    private void frameSelection(){
        Scene3dDocument.Item i=item();if(i==null){camera[3]=0;camera[4]=.5f;camera[5]=0;camera[2]=6;}
        else Scene3dGizmoMath.frame(camera,viewport.getWidth(),viewport.getHeight(),i);
        schedule();
    }
    private static float clamp(float v,float min,float max){return Math.max(min,Math.min(max,v));}
    private Scene3dGizmoMath.Drag axisDrag;
    private String dragTarget;

    private void updateTransformFields(Scene3dDocument.Item item,int group){
        for(int a=0;a<3;a++){
            TextView f=fields[group][a];String value=number(values(item,group)[a]);
            if(!value.contentEquals(f.getText()))f.setText(value);
        }
    }
    private void releaseAxis(){
        if(axisDrag!=null){axisDrag=null;dragTarget=null;gizmo.release();schedule();}
    }
    private final Scene3dGizmoMath.Pinch pinch=new Scene3dGizmoMath.Pinch();
    private float centerX,centerY,span;
    private void twoFingerMotion(View view,MotionEvent event){
        float x=(event.getX(0)+event.getX(1))*.5f,y=(event.getY(0)+event.getY(1))*.5f;
        float distance=(float)Math.hypot(event.getX(1)-event.getX(0),event.getY(1)-event.getY(0));
        if(span>=0){
            double zoom=pinch.factor(distance,view.getResources().getDisplayMetrics().density);
            Scene3dGizmoMath.navigate(camera,view.getWidth(),view.getHeight(),centerX,centerY,x,y,zoom);
            schedule();
        }else pinch.reset(distance);
        centerX=x;centerY=y;span=distance;
    }
    private void installGestures(Scene3dGizmoView view){
        view.setOnTouchListener((v,event)->{
            if(busy||closed)return true;
            float x=event.getX(),y=event.getY();
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                releaseAxis();
                dragging=false;gestureChanged=false;pinching=false;
                lastX=downX=x;lastY=downY=y;
                axisDrag=view.start(x,y);dragTarget=axisDrag==null?null:selected;
                if(axisDrag!=null)schedule();
            }
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN:return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    pinching=true;releaseAxis();span=-1;
                    if(event.getPointerCount()==2)twoFingerMotion(v,event);
                    return true;
                case MotionEvent.ACTION_POINTER_UP:
                    span=-1;return true;
                case MotionEvent.ACTION_MOVE:
                    if(pinching){
                        if(event.getPointerCount()==2)twoFingerMotion(v,event);
                        return true;
                    }
                    if(!dragging&&Math.hypot(x-downX,y-downY)>dp(4))dragging=true;
                    if(dragging){
                        if(axisDrag!=null){
                            Scene3dDocument.Item i=doc.find(dragTarget);
                            if(i!=null&&i.id.equals(selected)){
                                int group=axisDrag.g.mode-1;
                                float[] next=axisDrag.values(new Scene3dGizmoMath.Pt(x,y));
                                float[] previous=values(i,group);
                                if(!Arrays.equals(previous,next)){
                                    if(!gestureChanged){
                                        beginChange();gestureChanged=true;
                                        markTransformChanged();
                                    }
                                    System.arraycopy(next,0,previous,0,3);
                                    updateTransformFields(i,group);schedule();
                                }
                            }
                        }else{
                            float dx=(x-lastX)/dp(1),dy=(y-lastY)/dp(1);
                            if(tool==PAN){
                                Scene3dGizmoMath.navigate(camera,v.getWidth(),v.getHeight(),lastX,lastY,x,y,1);
                            }else{
                                camera[0]=(camera[0]-dx*.009f)%((float)(2*Math.PI));
                                camera[1]=clamp(camera[1]+dy*.007f,-1.3f,1.3f);
                            }
                            schedule();
                        }
                    }lastX=x;lastY=y;return true;
                case MotionEvent.ACTION_UP:
                    if(!dragging&&!pinching&&axisDrag==null&&tool<=SCALE){
                        Scene3dGizmoMath.Projection projection=new Scene3dGizmoMath.Projection(camera,v.getWidth(),v.getHeight());
                        select(Scene3dGizmoMath.pick(doc,projection,new Scene3dGizmoMath.Pt(x,y)));
                    }
                    releaseAxis();if(gestureChanged)refresh();return true;
                case MotionEvent.ACTION_CANCEL:
                    releaseAxis();if(gestureChanged)refresh();return true;
            }return true;
        });
    }
    @Override public void close(){
        if(closed)return;closed=true;handler.removeCallbacksAndMessages(null);
        if(page!=null)page.removeCallbacks(publish);
        if(thumbnail!=null){if(texturePreview!=null)texturePreview.setImageDrawable(null);thumbnail.recycle();thumbnail=null;}
        runtime.close();
    }
}
