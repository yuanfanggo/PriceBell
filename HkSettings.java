package app.price.bell;

import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;

final class HkSettings {
    static void update(Button button) {
        button.setText(HkVault.configured(button.getContext())?"港股行情 · 中金财富已配置":"港股行情 · 设置中金财富 API Key");
    }
    static void show(Main page,Button entry) {
        Context app=page.getApplicationContext();
        LinearLayout panel=page.group(null,false);
        int pad=page.dp(20);
        panel.setPadding(pad,pad,pad,0);
        page.label(panel,"港股补查会向新浪、腾讯发送股票代码。保存后，开市监测时会将 API Key 和港股代码发送至中金财富。密钥在本机加密保存，不随日志分享。",14,page.grey);
        TextView state=page.label(panel,HkVault.configured(app)?"已配置 · 留空可验证现有密钥":"未配置 · 当前使用新浪及腾讯",15,page.green);
        EditText input=page.input(panel,"粘贴个人 API Key",InputType.TYPE_CLASS_TEXT |
                InputType.TYPE_TEXT_VARIATION_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setSaveEnabled(false);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | EditorInfo.IME_ACTION_DONE);
        Button test=page.btn(panel,"验证行情（腾讯控股 00700）",null);
        page.label(panel,"验证会查询一次，不会自动保存。密钥不可用时尝试新浪及腾讯，可能延时约 15 分钟。",13,page.grey);
        ScrollView scroll=new ScrollView(page);
        scroll.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(page).setTitle("中金财富港股行情").setView(scroll)
                .setPositiveButton("加密保存",null).setNegativeButton("关闭",null).setNeutralButton("删除",null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnDismissListener(d->input.setText(""));
        dialog.show();
        Button save=dialog.getButton(AlertDialog.BUTTON_POSITIVE),delete=dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        delete.setVisibility(HkVault.configured(app)?View.VISIBLE:View.GONE);
        View.OnClickListener action=v->{
            String text=input.getText().toString().trim();
            if(v!=delete && !(v==test && text.isEmpty() && HkVault.configured(app)) &&
                    !text.matches("[A-Za-z0-9_+/=-]{32,4096}")){
                state.setText("请粘贴完整的 API Key，不含空格或引号");
                return;
            }
            for(Button b:new Button[]{save,delete,test})b.setEnabled(false);
            input.setEnabled(false);
            state.setText(v==test?"正在验证…":"正在更新本机配置…");
            new Thread(()->{
                String message;
                try {
                    if(v==delete){
                        HkVault.remove(app);
                        message="已删除密钥，港股使用新浪及腾讯";
                    }else if(v==save){
                        HkVault.save(app,text);
                        if(!text.equals(HkVault.read(app)))throw new IllegalStateException();
                        message="密钥已加密保存，可点验证行情";
                    }else{
                        Quote q=HkFeed.get("hk00700",text.isEmpty()?HkVault.read(app):text);
                        message="验证成功 · "+q.label+" · "+q.elapsed();
                    }
                }catch(HkFeed.InvalidKey e){message="鉴权失败，请检查密钥或重新申请";}
                catch(Exception e){message=v==test?"验证失败，请检查网络和行情权限":"本机密钥操作失败，请重试";}
                String result=message;
                page.runOnUiThread(()->{
                    if(page.isFinishing()||page.isDestroyed())return;
                    update(entry);
                    if(!dialog.isShowing())return;
                    if(v!=test)input.setText("");
                    state.setText(result);
                    input.setEnabled(true);
                    for(Button b:new Button[]{save,delete,test})b.setEnabled(true);
                    delete.setVisibility(HkVault.configured(app)?View.VISIBLE:View.GONE);
                });
            }).start();
        };
        test.setOnClickListener(action);
        save.setOnClickListener(action);
        delete.setOnClickListener(v->new AlertDialog.Builder(page).setMessage("删除本机密钥并恢复新浪及腾讯港股行情？")
            .setNegativeButton("取消",null).setPositiveButton("删除",(d,i)->action.onClick(delete)).show());
    }
}
