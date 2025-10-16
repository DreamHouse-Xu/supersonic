package com.tencent.supersonic.headless.server.listener;

import com.tencent.supersonic.common.pojo.Constants;
import com.tencent.supersonic.common.pojo.DataEvent;
import com.tencent.supersonic.common.pojo.enums.DictWordType;
import com.tencent.supersonic.common.pojo.enums.EventType;
import com.tencent.supersonic.headless.chat.knowledge.DictWord;
import com.tencent.supersonic.headless.chat.knowledge.helper.HanlpHelper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

@Component
@Slf4j
public class SchemaDictUpdateListener {

    /**
     *
     * @param dataEvent
     */
    @Async("eventExecutor")
    @EventListener
    public void onApplicationEvent(DataEvent dataEvent) {
        if (CollectionUtils.isEmpty(dataEvent.getDataItems())) {
            return;
        }

        dataEvent.getDataItems().forEach(dataItem -> {
            // word、nature、natureWithFrequency、alias 4个成员变量
            DictWord dictWord = new DictWord();
            dictWord.setWord(dataItem.getName());
            String sign = DictWordType.NATURE_SPILT;// "_"
            // DictWordType:METRIC("metric"),DIMENSION("dimension"),VALUE("value"),DATASET("dataSet"),NUMBER("m"),TAG("tag"),TERM("term"),SUFFIX("suffix")
            // TypeEnums:METRIC, DIMENSION, TAG, DOMAIN, DATASET, MODEL, UNKNOWN
            // 通过TypeEnums获取后缀:1-先查找DicWordType:TypeEnums.name ==DictWordType.name,2:如果找到返回dicWordType.type,否则:“”
            String suffixNature = DictWordType.getSuffixNature(dataItem.getType());
            // dataItem.type不通,nature也不一样,
            /**
             * 例如
             * MODEL:"_1_1",
             * DIMENSION:"_1_1dimension".
             * METRIC:"_1_3metric"...
             **/
            String nature = sign + dataItem.getModelId() + sign + dataItem.getId() + suffixNature;
            String natureWithFrequency = nature + " " + Constants.DEFAULT_FREQUENCY; //100000L
            dictWord.setNature(nature);
            dictWord.setNatureWithFrequency(natureWithFrequency);
            if (EventType.ADD.equals(dataEvent.getEventType())) {
                HanlpHelper.addToCustomDictionary(dictWord);
            } else if (EventType.DELETE.equals(dataEvent.getEventType())) {
                HanlpHelper.removeFromCustomDictionary(dictWord);
            } else if (EventType.UPDATE.equals(dataEvent.getEventType())) {
                HanlpHelper.removeFromCustomDictionary(dictWord);
                dictWord.setWord(dataItem.getNewName());
                HanlpHelper.addToCustomDictionary(dictWord);
            }
        });
    }
}
