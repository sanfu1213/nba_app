package com.example.myapplication.common;

import android.widget.ImageView;

import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.load.model.LazyHeaders;
import com.example.myapplication.R;

import java.util.Locale;

/**
 * 賽程用的球隊 Logo 載入器：
 * 1) 先用 TeamLogoRepo（記憶體/磁碟快取）秒取 URL
 * 2) 取不到就 fallback 到 ESPN PNG（不需 headers）
 * 3) 再失敗用佔位圖
 *
 * 備註：如你也想優先用 NBA CDN，可把第三參數 teamId 傳進來，會先嘗試
 *      https://cdn.nba.com/logos/nba/{teamId}/global/L/logo.png（帶必要 headers）。
 */
public final class ScheduleLogoLoader {

    private ScheduleLogoLoader() {}

    // NBA CDN 有時需要 header 才不會 403/AccessDenied
    private static final LazyHeaders NBA_HEADERS = new LazyHeaders.Builder()
            .addHeader("Referer", "https://www.nba.com/")
            .addHeader("User-Agent", "Mozilla/5.0 (Android) AppleWebKit/537.36 (KHTML, like Gecko) Chrome Mobile Safari/537.36")
            .build();

    /**
     * 載入球隊 Logo（賽程列表用）
     *
     * @param iv      目標 ImageView
     * @param abbr    縮寫（如 HOU / OKC）
     * @param teamId  NBA teamId（可為 null；提供時會先嘗試 NBA CDN PNG）
     */
    public static void load(ImageView iv, @Nullable String abbr, @Nullable String teamId) {
        // 1) 先從快取拿（SharedPreferences + 記憶體）
        String url = null;
        if (abbr != null) {
            url = TeamLogoRepo.getInstance().getLogo(abbr);
        }

        // 2) 若指定 teamId，優先嘗試 NBA 官方 PNG（帶 headers）
        if (url == null && teamId != null && !teamId.trim().isEmpty()) {
            String nbaPng = "https://cdn.nba.com/logos/nba/" + teamId.trim() + "/global/L/logo.png";
            loadWithHeadersThenFallback(iv, nbaPng, abbr);
            return;
        }

        // 3) 若快取有 URL，就直接用它（可能是 NBA 或其它來源）
        if (url != null && !url.isEmpty()) {
            loadDirectThenFallback(iv, url, abbr);
            return;
        }

        // 4) 全部沒資料 → 直接 ESPN
        loadEspnOrPlaceholder(iv, abbr);
    }

    /** 先嘗試帶 headers 的 NBA CDN，再錯誤時 fallback 到 ESPN，再錯誤用佔位。 */
    private static void loadWithHeadersThenFallback(ImageView iv, String primaryNbaUrl, @Nullable String abbr) {
        GlideUrl withHeaders = new GlideUrl(primaryNbaUrl, NBA_HEADERS);
        String espn = espnUrl(abbr);

        if (espn != null) {
            Glide.with(iv.getContext())
                    .load(withHeaders)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .placeholder(R.drawable.ic_team)
                    .error(
                            Glide.with(iv.getContext())
                                    .load(espn)
                                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                                    .placeholder(R.drawable.ic_team)
                                    .error(R.drawable.ic_team)
                    )
                    .into(iv);
        } else {
            Glide.with(iv.getContext())
                    .load(withHeaders)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .placeholder(R.drawable.ic_team)
                    .error(R.drawable.ic_team)
                    .into(iv);
        }
    }

    /** 先嘗試任意 URL，再錯誤時 fallback 到 ESPN，再錯誤用佔位。 */
    private static void loadDirectThenFallback(ImageView iv, String url, @Nullable String abbr) {
        String espn = espnUrl(abbr);

        if (espn != null) {
            Glide.with(iv.getContext())
                    .load(url)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .placeholder(R.drawable.ic_team)
                    .error(
                            Glide.with(iv.getContext())
                                    .load(espn)
                                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                                    .placeholder(R.drawable.ic_team)
                                    .error(R.drawable.ic_team)
                    )
                    .into(iv);
        } else {
            Glide.with(iv.getContext())
                    .load(url)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .placeholder(R.drawable.ic_team)
                    .error(R.drawable.ic_team)
                    .into(iv);
        }
    }

    /** 直接 ESPN，最後佔位。 */
    private static void loadEspnOrPlaceholder(ImageView iv, @Nullable String abbr) {
        String espn = espnUrl(abbr);
        if (espn != null) {
            Glide.with(iv.getContext())
                    .load(espn)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .placeholder(R.drawable.ic_team)
                    .error(R.drawable.ic_team)
                    .into(iv);
        } else {
            iv.setImageResource(R.drawable.ic_team);
        }
    }

    private static String espnUrl(@Nullable String abbr) {
        String code = normalizeEspnCode(abbr);
        return code == null ? null : "https://a.espncdn.com/i/teamlogos/nba/500/" + code + ".png";
    }

    /** ESPN 檔名規則（多數與 NBA 相同，少數需轉換） */
    @Nullable
    private static String normalizeEspnCode(@Nullable String abbrRaw) {
        if (abbrRaw == null || abbrRaw.isEmpty()) return null;
        String a = abbrRaw.trim().toUpperCase(Locale.ROOT);
        switch (a) {
            case "BRK": case "BKN": return "bkn";
            case "PHX": case "PHO": return "phx";
            case "GS":  case "GSW": return "gsw";
            case "NY":  case "NYK": return "nyk";
            case "SA":  case "SAS": return "sas";
            case "NO":  case "NOP": return "nop";
            case "WSH": case "WAS": return "was";
            default: return a.toLowerCase(Locale.ROOT);
        }
    }
}