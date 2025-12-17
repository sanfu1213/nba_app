package com.example.myapplication;

import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import java.util.List;

public class TacticsListActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tactics_list);

        // 取得分類（"offense" 或 "defense"）
        String category = getIntent().getStringExtra("category");

        // 取得該分類的戰術資料
        List<Tactic> data = TacticsData.getTactics(category);

        // 綁定 ViewPager2
        ViewPager2 pager = findViewById(R.id.tacticsPager);
        pager.setAdapter(new TacticsPagerAdapter(data));
        pager.setOffscreenPageLimit(1);

        // 頁碼圓點（底部 TabLayout）
        TabLayout dots = findViewById(R.id.pageDots);
        if (dots != null) {
            int pageCount = (data.size() + 2) / 3; // 每頁 3 個

            // 用自訂小圓 View 當每個 tab；預設未選樣式
            new TabLayoutMediator(dots, pager, (tab, position) -> {
                View dot = new View(this);
                int size = (int) TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP, 8, getResources().getDisplayMetrics());
                int gap = (int) TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP, 6, getResources().getDisplayMetrics());
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
                lp.setMargins(gap, gap, gap, gap);
                dot.setLayoutParams(lp);
                dot.setBackgroundResource(R.drawable.dot_unselected);
                tab.setCustomView(dot);
            }).attach();

            // 根據選取狀態切換圓點樣式
            dots.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
                @Override public void onTabSelected(TabLayout.Tab tab) {
                    View v = tab.getCustomView();
                    if (v != null) v.setBackgroundResource(R.drawable.dot_selected);
                }
                @Override public void onTabUnselected(TabLayout.Tab tab) {
                    View v = tab.getCustomView();
                    if (v != null) v.setBackgroundResource(R.drawable.dot_unselected);
                }
                @Override public void onTabReselected(TabLayout.Tab tab) { }
            });

            // 設定初始頁為已選樣式；只有一頁就隱藏圓點
            TabLayout.Tab init = dots.getTabAt(pager.getCurrentItem());
            if (init != null && init.getCustomView() != null) {
                init.getCustomView().setBackgroundResource(R.drawable.dot_selected);
            }
            dots.setVisibility(pageCount <= 1 ? View.GONE : View.VISIBLE);
        }
    }
}
