package com.cool.core.util;

import net.sourceforge.pinyin4j.PinyinHelper;
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType;
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat;
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType;
import net.sourceforge.pinyin4j.format.exception.BadHanyuPinyinOutputFormatCombination;

public class PinyinUtils {

    /**
     * 中文转拼音（无分隔符）
     * @param chinese 中文字符串
     * @return 拼音用户名（如：zhangsan）
     */
    public static String toPinyinUsername(String chinese) {
        HanyuPinyinOutputFormat format = new HanyuPinyinOutputFormat();
        format.setCaseType(HanyuPinyinCaseType.LOWERCASE);  // 小写 
        format.setToneType(HanyuPinyinToneType.WITHOUT_TONE);  // 无声调

        try {
            StringBuilder pinyin = new StringBuilder();
            for (char c : chinese.toCharArray())  {
                // 处理中文字符 
                if (Character.toString(c).matches("[\\u4E00-\\u9FA5]"))  {
                    String[] pinyins = PinyinHelper.toHanyuPinyinStringArray(c,  format);
                    if (pinyins != null && pinyins.length  > 0) {
                        pinyin.append(pinyins[0]);  // 默认取第一个读音 
                    }
                }
                // 保留已有英文字符 
                else if (Character.isLetter(c))  {
                    pinyin.append(Character.toLowerCase(c));
                }
            }
            return pinyin.toString();
        } catch (BadHanyuPinyinOutputFormatCombination e) {
            throw new IllegalArgumentException("拼音转换失败", e);
        }
    }
}