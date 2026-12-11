package com.typinggame.dict.service;

import com.typinggame.dict.entity.CustomDictionary;
import com.typinggame.dict.repository.CustomDictionaryRepository;
import com.typinggame.dict.repository.DictionaryWordRepository;
import com.typinggame.dict.support.dictionary.DictionaryFileStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 账号注销清理：删除该用户自定义词库、词条与词库文件。
 * 先按词库删词条、再删文件与词库行；文件删除为尽力而为，失败不影响数据库清理。
 */
@Service
public class AccountDataDeletionService {

    private static final Logger log = LoggerFactory.getLogger(AccountDataDeletionService.class);

    private final CustomDictionaryRepository dictionaryRepository;
    private final DictionaryWordRepository wordRepository;
    private final DictionaryFileStore fileStore;

    public AccountDataDeletionService(CustomDictionaryRepository dictionaryRepository,
                                      DictionaryWordRepository wordRepository,
                                      DictionaryFileStore fileStore) {
        this.dictionaryRepository = dictionaryRepository;
        this.wordRepository = wordRepository;
        this.fileStore = fileStore;
    }

    /** 删除指定用户全部自定义词库数据，幂等。 */
    @Transactional
    public boolean deleteUserData(Integer userId) {
        if (userId == null) {
            return false;
        }
        List<CustomDictionary> dictionaries = dictionaryRepository.findByUserId(userId);
        for (CustomDictionary dictionary : dictionaries) {
            wordRepository.deleteByDictId(dictionary.getDictId());
            fileStore.deleteQuietly(dictionary.getFileName());
        }
        dictionaryRepository.deleteByUserId(userId);
        log.info("账号注销已清理 dict 数据, userId={}, 词库数={}", userId, dictionaries.size());
        return true;
    }
}
