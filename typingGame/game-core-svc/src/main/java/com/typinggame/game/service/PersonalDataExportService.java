package com.typinggame.game.service;

/**
 * 个人训练数据导出：只导出当前登录用户本人的对局、字符统计与公开档案快照。
 * JSON 为完整结构，CSV 为对局明细表；格式与字段语义保持稳定（schemaVersion=1）。
 */
public interface PersonalDataExportService {

    /** 生成导出文件；format 仅接受 json / csv（忽略大小写），非法值抛 400。 */
    ExportFile export(Integer userId, String format);

    /** 导出文件内容与下载元数据。 */
    record ExportFile(byte[] content, String contentType, String filename) {
    }
}
