package app.price.bell;

import android.os.*;
import android.text.*;
import android.widget.*;
import java.util.List;
import java.util.concurrent.*;

final class Suggestions implements TextWatcher {
    private final Main page;
    private final Spinner market;
    private final EditText input, price;
    private final LinearLayout rows;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ScheduledThreadPoolExecutor pool = new ScheduledThreadPoolExecutor(2);
    private ScheduledFuture<?> pending;
    private int generation;
    private boolean selecting;

    Suggestions(Main page, Spinner market, EditText input, EditText price, LinearLayout rows) {
        this.page = page;
        this.market = market;
        this.input = input;
        this.price = price;
        this.rows = rows;
        pool.setRemoveOnCancelPolicy(true);
        input.addTextChangedListener(this);
    }

    public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
    public void onTextChanged(CharSequence s,int start,int before,int count) {}
    public void afterTextChanged(Editable value) {
        int request = ++generation;
        if (pending != null) pending.cancel(true);
        rows.removeAllViews();
        String q = value.toString().trim();
        if (selecting || q.isEmpty() || q.length() > 48) return;
        page.label(rows,"正在查找股票…",13,page.grey);
        pending = pool.schedule(() -> {
            try {
                List<StockSearch.Match> matches = StockSearch.query(q);
                ui.post(() -> display(request,matches));
            } catch (Exception e) {
                ui.post(() -> display(request,null));
            }
        },350,TimeUnit.MILLISECONDS);
    }

    private void display(int request,List<StockSearch.Match> matches) {
        if (request != generation) return;
        rows.removeAllViews();
        if (matches == null || matches.isEmpty()) {
            page.label(rows, (matches == null ? "搜索暂不可用" : "未找到匹配股票") + "，可直接输入代码",13,page.grey);
            return;
        }
        for (StockSearch.Match item : matches) {
            Button button = page.btn(rows,item.toString(),v -> {
                market.setSelection(item.market);
                selecting = true;
                input.setText(item.code);
                input.setSelection(item.code.length());
                selecting = false;
                page.label(rows,"已选择  " + item,14,page.green);
                price.requestFocus();
            });
            button.setAllCaps(false);
            button.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
            button.setMinHeight(page.dp(48));
        }
    }

    void close() {
        generation++;
        pool.shutdownNow();
        ui.removeCallbacksAndMessages(null);
    }
}
