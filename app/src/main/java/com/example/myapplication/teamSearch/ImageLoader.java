// app/src/main/java/com/example/myapplication/teamSearch/ImageLoader.java
package com.example.myapplication.teamSearch;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import android.util.Log;
import android.widget.ImageView;

import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.example.myapplication.R;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class ImageLoader {
    private ImageLoader() {}

    private static final String TAG = "ImageLoaderAssets";

    /** abbr -> 檔名 */
    private static final Map<String, String> ABBR_TO_FILE = buildAbbrMap();
    /** team_id -> abbr */
    private static final Map<String, String> ID_TO_ABBR = buildIdMap();

    // ================== 公用載圖 ==================

    /** 一般網址載入，附佔位圖。 */
    public static void loadUrl(ImageView iv, @Nullable String url, int placeholderRes) {
        Glide.with(iv.getContext())
                .load(url)
                .placeholder(placeholderRes)
                .error(placeholderRes)
                .into(iv);
    }

    /** 玩家頭像：primary 失敗時以官方 CDN 依 playerId 備援。 */
    public static void loadPlayerHead(ImageView iv,
                                      @Nullable String primaryUrl,
                                      @Nullable String playerId,
                                      int placeholderRes) {
        String fb = (playerId != null && !playerId.trim().isEmpty())
                ? "https://cdn.nba.com/headshots/nba/latest/1040x760/" + playerId.trim() + ".png"
                : null;

        RequestBuilder<?> fallback = Glide.with(iv.getContext()).load(fb).error(placeholderRes);
        Glide.with(iv.getContext())
                .load(primaryUrl)
                .placeholder(placeholderRes)
                .error(fallback)
                .into(iv);
    }

    // ================== 隊徽載入 ==================

    /** 賽程與隊伍查詢共用版本（保持舊簽名） */
    public static void loadGameLogo(ImageView iv,
                                    @Nullable String abbrRaw,
                                    @Nullable String nameRaw,
                                    @Nullable String teamIdRaw) {
        loadTeamLogo(iv, /*url*/ null, abbrRaw, teamIdRaw);
    }

    /**
     * 隊徽載入流程：
     * 1) 先用 assets/nba_logos/{abbr}.png
     * 2) 若 assets 沒有且有 url，改走網路
     * 3) 都失敗 → ic_team
     */
    public static void loadTeamLogo(ImageView iv,
                                    @Nullable String url,
                                    @Nullable String abbrRaw,
                                    @Nullable String teamIdRaw) {
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iv.setAdjustViewBounds(false);

        String abbr = normAbbr(abbrRaw);
        String id   = normId(teamIdRaw);
        if (abbr == null && id != null) abbr = ID_TO_ABBR.get(id);

        // 先 assets
        if (abbr != null && tryLoadFromAssets(iv, abbr)) return;

        // 再網址
        if (!TextUtils.isEmpty(url)) {
            loadUrl(iv, url, R.drawable.ic_team);
            return;
        }

        // 最後佔位
        iv.setImageResource(R.drawable.ic_team);
    }

    private static boolean tryLoadFromAssets(ImageView iv, String abbrUpper) {
        String fileName = ABBR_TO_FILE.get(abbrUpper);
        if (fileName == null) fileName = abbrUpper.toLowerCase(Locale.US) + ".png";
        AssetManager am = iv.getContext().getAssets();
        try (InputStream is = am.open("nba_logos/" + fileName)) {
            Bitmap bmp = BitmapFactory.decodeStream(is);
            iv.setImageBitmap(bmp);
            return true;
        } catch (IOException e) {
            Log.w(TAG, "asset not found: nba_logos/" + fileName);
            return false;
        }
    }

    // ================== 工具 ==================
    @Nullable
    private static String normAbbr(@Nullable String a) {
        if (a == null) return null;
        String t = a.trim();
        if (t.isEmpty() || "-".equals(t)) return null;
        return t.toUpperCase(Locale.US);
    }

    @Nullable
    private static String normId(@Nullable String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.matches("^\\d{10}$") ? t : null;
    }

    private static Map<String, String> buildAbbrMap() {
        Map<String, String> m = new HashMap<>();
        // assets/nba_logos 需放對應檔案
        m.put("ATL","atl.png");
        m.put("BKN","bkn.png");
        m.put("BOS","bos.png");
        m.put("CHA","cha.png");
        m.put("CHI","chi.png");
        m.put("CLE","cle.png");
        m.put("DAL","dal.png");
        m.put("DEN","den.png");
        m.put("DET","det.png");
        m.put("GSW","gsw.png");
        m.put("HOU","hou.png");
        m.put("IND","ind.png");
        m.put("LAC","lac.png");
        m.put("LAL","lal.png");
        m.put("MEM","mem.png");
        m.put("MIA","mia.png");
        m.put("MIL","mil.png");
        m.put("MIN","min.png");
        m.put("NOP","nop.png");
        m.put("NYK","nyk.png");
        m.put("OKC","okc.png");
        m.put("ORL","orl.png");
        m.put("PHI","phi.png");
        m.put("PHX","phx.png");
        m.put("POR","por.png");
        m.put("SAC","sac.png");
        m.put("SAS","sas.png");
        m.put("TOR","tor.png");
        m.put("UTA","uta.png");
        m.put("WAS","was.png");
        return m;
    }

    private static Map<String, String> buildIdMap() {
        Map<String, String> m = new HashMap<>();
        m.put("1610612737","ATL");
        m.put("1610612738","BOS");
        m.put("1610612751","BKN");
        m.put("1610612766","CHA");
        m.put("1610612741","CHI");
        m.put("1610612739","CLE");
        m.put("1610612742","DAL");
        m.put("1610612743","DEN");
        m.put("1610612765","DET");
        m.put("1610612744","GSW");
        m.put("1610612745","HOU");
        m.put("1610612754","IND");
        m.put("1610612746","LAC");
        m.put("1610612747","LAL");
        m.put("1610612763","MEM");
        m.put("1610612748","MIA");
        m.put("1610612749","MIL");
        m.put("1610612750","MIN");
        m.put("1610612740","NOP");
        m.put("1610612752","NYK");
        m.put("1610612760","OKC");
        m.put("1610612753","ORL");
        m.put("1610612755","PHI");
        m.put("1610612756","PHX");
        m.put("1610612757","POR");
        m.put("1610612758","SAC");
        m.put("1610612759","SAS");
        m.put("1610612761","TOR");
        m.put("1610612762","UTA");
        m.put("1610612764","WAS");
        return m;
    }

    /** 舊版保留：主要載入失敗時用 fallbackUrl。 */
    public static void loadWithFallback(ImageView iv, String primaryUrl, String fallbackUrl, int placeholderRes) {
        RequestBuilder<?> fb = Glide.with(iv.getContext()).load(fallbackUrl).error(placeholderRes);
        Glide.with(iv.getContext())
                .load(primaryUrl)
                .placeholder(placeholderRes)
                .error(fb)
                .into(iv);
    }
}