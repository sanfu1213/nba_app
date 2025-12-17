package com.example.myapplication;

import java.util.ArrayList;
import java.util.List;

public class TacticsData {
    public static List<Tactic> getTactics(String category) {
        List<Tactic> list = new ArrayList<>();

        if (category.equals("offense")) {
            list.add(new Tactic("擋拆戰術",
                    "持球者利用隊友掩護後突破或傳球",
                    "創造 mismatch 或得分機會"));

            list.add(new Tactic("傳切配合",
                    "傳球後快速切入再接球",
                    "擾亂防守、切入得分"));

            list.add(new Tactic("三角進攻",
                    "形成三角形陣型進行攻擊",
                    "創造內外線平衡空間"));

            list.add(new Tactic("牛角戰術",
                    "兩名球員站在高位肘區兩側（像牛角），後衛在頂端持球啟動進攻。",
                    "可延伸成擋拆、手遞手、弱邊 Cut 等多種變化，用於創造中距離、切入通道與外線空檔。"));

            list.add(new Tactic("西班牙擋拆",
                    "在高位擋拆的同時，由後方第三名射手執行反向掩護（back screen），形成雙層進攻威脅。",
                    "能快速創造超大空檔：三分投射、roll-in 內切、弱邊單打，是現代 NBA 最主流的進階擋拆戰術之一。"));

            list.add(new Tactic("電梯門戰術",
                    "兩名內線站在兩側，射手從中間穿過後，兩人同時向內『關門』製造封閉式掩護。",
                    "為射手創造大幅度外線空檔，是勇士與國王常用的弱邊射手戰術，用於快速得分或結尾戰術。"));
        }
        else {
            // 1. 2-3 區域聯防
            list.add(new Tactic(
                    "2-3 區域聯防",
                    "兩外三內站位，外圍壓迫投射，內線專注守禁區。",
                    "保護油漆區、迫使對手外線出手。"
            ));

            // 2. 盯人防守
            list.add(new Tactic(
                    "盯人防守",
                    "每位防守者一對一追防對位球員，保持壓迫。",
                    "最基本且穩定的防守方式，廣泛適用各種陣容。"
            ));

            // 3. 箱型一人盯防（Box-and-One）
            list.add(new Tactic(
                    "箱型一人盯防",
                    "四名球員採箱型區域站位，一人專門盯防對方主力得分手。",
                    "對付單點高火力球員的有效策略。"
            ));

            // 4. 全場人盯人（Full-Court Man）
            list.add(new Tactic(
                    "全場人盯人",
                    "從全場開始一對一壓迫，干擾推進與傳球節奏。",
                    "拖慢對手進攻、逼迫錯誤、提高控球壓力。"
            ));

            // 5. 全場 1-2-1-1 壓迫（Diamond Press）
            list.add(new Tactic(
                    "全場 1-2-1-1 壓迫",
                    "依 1-2-1-1 四線站位：第一線干擾發球，兩側提前包夾與封邊，" +
                            "中線預判攔截，最後一人保護籃下。",
                    "用於追分、製造失誤與加快節奏，是高壓迫性的全場陷阱防守。"
            ));


            // 6. 三角二人盯防（Triangle-and-Two）
            list.add(new Tactic(
                    "三角二人盯防",
                    "三人守三角區域，兩人盯防對手最強的兩名外線或得分點。",
                    "針對雙核心外線球隊的防守策略。"
            ));
        }

        return list;
    }
}
