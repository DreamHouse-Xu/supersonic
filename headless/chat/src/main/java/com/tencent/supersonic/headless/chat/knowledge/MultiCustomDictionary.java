package com.tencent.supersonic.headless.chat.knowledge;

import com.hankcs.hanlp.HanLP;
import com.hankcs.hanlp.collection.trie.DoubleArrayTrie;
import com.hankcs.hanlp.collection.trie.bintrie.BinTrie;
import com.hankcs.hanlp.corpus.io.ByteArray;
import com.hankcs.hanlp.corpus.io.IOUtil;
import com.hankcs.hanlp.corpus.tag.Nature;
import com.hankcs.hanlp.dictionary.CoreDictionary;
import com.hankcs.hanlp.dictionary.DynamicCustomDictionary;
import com.hankcs.hanlp.dictionary.other.CharTable;
import com.hankcs.hanlp.seg.common.Term;
import com.hankcs.hanlp.utility.LexiconUtility;
import com.hankcs.hanlp.utility.TextUtility;
import com.tencent.supersonic.common.pojo.Constants;
import com.tencent.supersonic.common.pojo.enums.DictWordType;
import com.tencent.supersonic.headless.chat.knowledge.helper.HanlpHelper;

import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import static com.hankcs.hanlp.utility.Predefine.logger;

/**
 * 用户自定义词典
 *      * 用于储存用户动态插入词条的二分trie树
 *      public BinTrie<CoreDictionary.Attribute> trie;
  *      * dat:词典对象===》用于储存文件中的词条---
  *      public DoubleArrayTrie<CoreDictionary.Attribute> dat;
  *      * 本词典是从哪些路径加载得到的
 *     public String path[];
 *  这个MultiCustomDictionary
 *  1、优化了针对相同词,词属性进行合并的特性
 *  2、构建SearchService中用于前缀检索的词条的二分trie树(后缀检索的BinTrie<List<String>> suffixTrie;)
 *      BinTrie<List<String>> trie;
 *  3、构建KnowledgeBaseService 中的`维度id值`与`维度名小写别名词条集合`映射关系
 */
public class MultiCustomDictionary extends DynamicCustomDictionary {

    public static int MAX_SIZE = 10;
    public static Boolean removeDuplicates = true;
    public static ConcurrentHashMap<String, PriorityQueue<Term>> NATURE_TO_VALUES =
            new ConcurrentHashMap<>();
    private static boolean addToSuggesterTrie = true;

    public MultiCustomDictionary() {
        this(HanLP.Config.CustomDictionaryPath);
    }

    public MultiCustomDictionary(String... path) {
        super(path);
    }

    /**
     * * load dictionary
     * 加载指定路径的自定义词典
     * @param path
     * @param defaultNature
     * @param map
     * @param customNatureCollector
     * @param addToSuggeterTrie
     * @return
     */
    public static boolean load(String path, Nature defaultNature,
            TreeMap<String, CoreDictionary.Attribute> map,
            LinkedHashSet<Nature> customNatureCollector, boolean addToSuggeterTrie) {
        try {
            String splitter = "\\s";
            if (path.endsWith(".csv")) {
                splitter = ",";
            }

            BufferedReader br =
                    new BufferedReader(new InputStreamReader(IOUtil.newInputStream(path), "UTF-8"));
            boolean firstLine = true;

            while (true) {
                String[] param;
                do {
                    String line;
                    if ((line = br.readLine()) == null) {
                        br.close();
                        return true;
                    }

                    if (firstLine) {
                        line = IOUtil.removeUTF8BOM(line);
                        firstLine = false;
                    }
                    // remove tab character
                    line = line.replaceAll("\t", "");

                    param = line.split(splitter);
                } while (param[0].length() == 0);

                if (HanLP.Config.Normalization) {
                    param[0] = CharTable.convert(param[0]);
                }
                //在 HanLP 自定义词典文件格式中，每行数据的格式为:词语 词性1 频率1 词性2 频率2 词性3 频率3 ...
                //第一个字段（param[0]）是词语本身,因此词性数量 = (总字段数 - 1) / 2
                int natureCount = (param.length - 1) / 2;
                CoreDictionary.Attribute attribute;
                // 词语存在大写字母
                boolean isLetters = isLetters(param[0]);
                String original = null;
                // ‘#’ replace to space
                String word = getWordBySpace(param[0]);
                //处理包含大写字母的词条，为其创建小写别名并添加到知识库的维度值映射中
//                业务价值
//                提升查询体验：用户输入小写形式也能匹配到大写词条
//                增强知识库完整性：丰富维度值的别名映射关系
//                兼容性处理：处理现实中常见的大小写混用场景
                if (isLetters) {
                    original = word;
                    // word = word.toLowerCase();
                    // 加入小写别名
                    if (!original.equals(word.toLowerCase())) {
                        DictWord dictWord = new DictWord();
                        String nature = param[1];
                        dictWord.setNatureWithFrequency(String.format("%s " + Constants.DEFAULT_FREQUENCY, nature));
                        dictWord.setWord(word);
                        dictWord.setAlias(word.toLowerCase());
                        String[] split = nature.split(DictWordType.NATURE_SPILT);
                        if (split.length >= 2) {
                            //提取最后一个部分作为维度ID（dimId）
                            Long dimId = Long.parseLong(
                                    nature.split(DictWordType.NATURE_SPILT)[split.length - 1]);
                            // 将当前词条的小写形式作为别名添加到对应维度中
                            KnowledgeBaseService.addDimValueAlias(dimId, Arrays.asList(dictWord));
                        }
                    }
                }
                if (natureCount == 0) {
                    attribute = new CoreDictionary.Attribute(defaultNature);
                } else {
                    attribute = new CoreDictionary.Attribute(natureCount);

                    for (int i = 0; i < natureCount; ++i) {
                        attribute.nature[i] = LexiconUtility.convertStringToNature(param[1 + 2 * i],
                                customNatureCollector);
                        attribute.frequency[i] = Integer.parseInt(param[2 + 2 * i]);
                        attribute.originals[i] = original;
                        attribute.totalFrequency += attribute.frequency[i];
                    }
                }
                // 这里针对相同的词,有多个词性时,词属性进行merge合并
                if (removeDuplicates && map.containsKey(word)) {
                    attribute = DictionaryAttributeUtil.getAttribute(map.get(word), attribute);
                }
                map.put(word, attribute);
                if (addToSuggeterTrie) {
                    // 构建BinTrie:trie word词 --- 词性name列表
                    SearchService.put(word, attribute);
                }
                //NATURE_TO_VALUES:按词性分类存储 key:词性,value:使用 PriorityQueue 按词频降序排列词条,最多10个
                for (int i = 0; i < attribute.nature.length; i++) {
                    Nature nature = attribute.nature[i];
                    PriorityQueue<Term> priorityQueue = NATURE_TO_VALUES.get(nature.toString());
                    if (Objects.isNull(priorityQueue)) {
                        priorityQueue = new PriorityQueue<>(MAX_SIZE,
                                Comparator.comparingInt(Term::getFrequency).reversed());
                        NATURE_TO_VALUES.put(nature.toString(), priorityQueue);
                    }
                    Term term = new Term(word, nature);
                    term.setFrequency(attribute.frequency[i]);
                    if (!priorityQueue.contains(term) && priorityQueue.size() < MAX_SIZE) {
                        priorityQueue.add(term);
                    }
                }
            }
        } catch (Exception var12) {
            logger.severe("自定义词典" + path + "读取错误！" + var12);
            return false;
        }
    }

    public boolean load(String... path) {
        this.path = path;
        long start = System.currentTimeMillis();
        if (!this.loadMainDictionary(path[0])) {
            logger.warning("自定义词典" + Arrays.toString(path) + "加载失败");
            return false;
        } else {
            logger.info("自定义词典加载成功:" + this.dat.size() + "个词条，耗时"
                    + (System.currentTimeMillis() - start) + "ms");
            this.path = path;
            return true;
        }
    }

    /**
     * * load main dictionary
     *主要功能
     * 1、词典加载入口
     *  - 作为自定义词典的主要加载方法，协调整个加载流程
     * 2、缓存机制处理
     *  -首先尝试通过 loadDat 方法从缓存文件加载词典
     *  -如果缓存可用且无需更新，则直接返回 true
     * 3、词典文件解析
     *  -遍历所有传入的词典路径 path
     *  -解析文件名中的默认词性信息（如"词典名 词性.txt"格式）
     *  -调用 load 方法加载每个词典文件的内容
     * 4、数据结构构建
     *  -使用 TreeMap<String, CoreDictionary.Attribute> 收集所有词典条目
     *  -构建 DoubleArrayTrie 结构以提高查询效率
     * 5、缓存文件生成
     *  -如果 isCache 为 true，将加载的词典数据序列化保存为 .bin 文件
     *  -缓存文件名为 mainPath + ".bin"，用于下次快速加载
     * 6、错误处理
     *  -处理文件不存在、读取错误等异常情况
     *  -记录详细的日志信息
     * 该方法实现了完整的词典加载生命周期：缓存检查 → 文件解析 → 数据构建 → 缓存保存。
     * @param mainPath
     * @param path
     * @param dat
     * @param isCache
     * @param addToSuggestTrie
     * @return
     */
    public static boolean loadMainDictionary(String mainPath, String[] path,
            DoubleArrayTrie<CoreDictionary.Attribute> dat, boolean isCache,
            boolean addToSuggestTrie) {
        logger.info("自定义词典开始加载:" + mainPath);
        if (loadDat(mainPath, dat)) {
            return true;
        } else {
            // 作为dat构建的参数,也是词 <-> 词属性(可能有多个词性、词频) 的map
            TreeMap<String, CoreDictionary.Attribute> map = new TreeMap();
            // 收集所有词性Nature
            LinkedHashSet customNatureCollector = new LinkedHashSet();

            try {
                for (String p : path) {
                    Nature defaultNature = Nature.n;
                    File file = new File(p);
                    String fileName = file.getName();
                    //因为在HanLP的自定义词典文件命名规范中，文件名可能采用以下格式 “词典名 词性.txt”
                    int cut = fileName.lastIndexOf(32);
                    if (cut > 0) {
                        String nature = fileName.substring(cut + 1);
                        p = file.getParent() + File.separator + fileName.substring(0, cut);

                        try {
                            defaultNature = LexiconUtility.convertStringToNature(nature,
                                    customNatureCollector);
                        } catch (Exception var16) {
                            logger.severe("配置文件【" + p + "】写错了！" + var16);
                            continue;
                        }
                    }

                    logger.info("以默认词性[" + defaultNature + "]加载自定义词典" + p + "中……");
                    boolean success =  load(p, defaultNature, map, customNatureCollector, addToSuggestTrie);
                    if (!success) {
                        logger.warning("失败：" + p);
                    }
                }

                if (map.size() == 0) {
                    logger.warning("没有加载到任何词条");
                    map.put("未##它", null);
                }

                logger.info("正在构建DoubleArrayTrie……");
                dat.build(map);
                if (addToSuggestTrie) {
//                     SearchService.save();
                }
                if (isCache) {
                    // 缓存成dat文件，下次加载会快很多
                    logger.info("正在缓存词典为dat文件……");
                    // 缓存值文件
                    List<CoreDictionary.Attribute> attributeList =
                            new LinkedList<CoreDictionary.Attribute>();
                    for (Map.Entry<String, CoreDictionary.Attribute> entry : map.entrySet()) {
                        attributeList.add(entry.getValue());
                    }

                    DataOutputStream out = new DataOutputStream(
                            new BufferedOutputStream(IOUtil.newOutputStream(mainPath + ".bin")));
                    if (customNatureCollector.isEmpty()) {
                        for (int i = Nature.begin.ordinal() + 1; i < Nature.values().length; ++i) {
                            Nature nature = Nature.values()[i];
                            if (Objects.nonNull(nature)) {
                                customNatureCollector.add(nature);
                            }
                        }
                    }
                    //向bin文件写入 自定义词性列表
                    IOUtil.writeCustomNature(out, customNatureCollector);
                    out.writeInt(attributeList.size());
                    //向bin文件写入 每个词对应的属性
                    for (CoreDictionary.Attribute attribute : attributeList) {
                        attribute.save(out);
                    }
                    //向bin文件写入dat(由词-词属性(词性,词频)map 构建)
                    dat.save(out);
                    out.close();
                }
            } catch (FileNotFoundException var17) {
                logger.severe("自定义词典" + mainPath + "不存在！" + var17);
                return false;
            } catch (IOException var18) {
                logger.severe("自定义词典" + mainPath + "读取错误！" + var18);
                return false;
            } catch (Exception var19) {
                logger.warning(
                        "自定义词典" + mainPath + "缓存失败！\n" + TextUtility.exceptionToString(var19));
            }

            return true;
        }
    }

    /**
     * 如果无法加载mainPath缓存路径的bin文件(例如有新增的txt文件或者没有bin文件)
     * 则尝试全量加载&解析txt文件,缓存成bin文件
     * @param mainPath 词典路径（+.bin等于缓存路径）
     * @return
     */
    public boolean loadMainDictionary(String mainPath) {
        return loadMainDictionary(mainPath, this.path, this.dat, true, addToSuggesterTrie);
    }

    public static boolean loadDat(String path, DoubleArrayTrie<CoreDictionary.Attribute> dat) {
        return loadDat(path, HanLP.Config.CustomDictionaryPath, dat);
    }

    /**
     * 从缓存文件加载词典数据：尝试从 .bin 二进制缓存文件中加载自定义词典数据
     *
     * @param path
     * @param customDicPath
     * @param dat
     * @return
     */
    public static boolean loadDat(String path, String[] customDicPath,
            DoubleArrayTrie<CoreDictionary.Attribute> dat) {
        try {
            if (HanLP.Config.CustomDictionaryAutoRefreshCache
                    //是检查自定义词典是否需要更新，具体来说就是判断词典的源文件是否有比现有的缓存文件（.bin 文件）更新的内容。如果源文件有修改，则删除旧的缓存文件并返回 true，表示需要重新加载词典；否则返回 false
                    //判断是否需要重建缓存 根据源文件与 .bin 缓存文件的时间戳对比决定是否重建缓存
                    // 自动清理旧缓存 发现源文件更新后自动删除旧 .bin 文件
                    //支持多文件检测 可同时监控多个自定义词典文件的变化情况
                    && DynamicCustomDictionary.isDicNeedUpdate(path, customDicPath)) {
                //不应该使用当前的 .bin 缓存文件,强制重新从原始词典文件加载数据并重建缓存
                return false;
            } else {
                ByteArray byteArray = ByteArray.createByteArray(path + ".bin");
                if (byteArray == null) {
                    return false;
                } else {
                    int size = byteArray.nextInt();
                    if (size < 0) {
                        while (true) {
                            ++size;
                            if (size > 0) {
                                size = byteArray.nextInt();
                                break;
                            }

                            Nature.create(byteArray.nextString());
                        }
                    }

                    CoreDictionary.Attribute[] attributes = new CoreDictionary.Attribute[size];
                    Nature[] natureIndexArray = Nature.values();

                    for (int i = 0; i < size; ++i) {
                        int currentTotalFrequency = byteArray.nextInt();
                        int length = byteArray.nextInt();
                        attributes[i] = new CoreDictionary.Attribute(length);
                        attributes[i].totalFrequency = currentTotalFrequency;

                        for (int j = 0; j < length; ++j) {
                            attributes[i].nature[j] = natureIndexArray[byteArray.nextInt()];
                            attributes[i].frequency[j] = byteArray.nextInt();
                        }
                    }

                    if (!dat.load(byteArray, attributes)) {
                        return false;
                    } else {
                        return true;
                    }
                }
            }
        } catch (Exception var11) {
            logger.warning("读取失败，问题发生在" + TextUtility.exceptionToString(var11));
            return false;
        }
    }

    public static boolean isLetters(String str) {
        char[] chars = str.toCharArray();
        if (chars.length <= 1) {
            return false;
        }
        for (int i = 0; i < chars.length; i++) {
            if ((chars[i] >= 'A' && chars[i] <= 'Z')) {
                return true;
            }
        }
        return false;
    }

    public static boolean isLowerLetter(String str) {
        char[] chars = str.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            if ((chars[i] >= 'a' && chars[i] <= 'z')) {
                return true;
            }
        }
        return false;
    }

    public static String getWordBySpace(String word) {
        if (word.contains(HanlpHelper.SPACE_SPILT)) {
            return word.replace(HanlpHelper.SPACE_SPILT, " ");
        }
        return word;
    }

    /**
     * 重新加载词典
     * @return
     */
    public boolean reload() {
        if (this.path != null && this.path.length != 0) {
            IOUtil.deleteFile(this.path[0] + ".bin");
            Boolean loadCacheOk = this.loadDat(this.path[0], this.path, this.dat);
            if (!loadCacheOk) {
                return this.loadMainDictionary(this.path[0], this.path, this.dat, true,
                        addToSuggesterTrie);
            }
        }
        return false;
    }
    /**
     * 往自定义词典中插入一个新的词条（词性合并模式）
     * 动态增删不会持久化到词典文件
     * @param word 词语
     * @param natureWithFrequency 词性和频率的组合字符串，格式如"nz 10"
     * @return 插入成功返回true，失败返回false
     */
    public synchronized boolean insert(String word, String natureWithFrequency) {
        if (word == null) {
            return false;
        } else {
            // 如果启用了标准化配置，则对词语进行字符标准化转换
            if (HanLP.Config.Normalization) {
                word = CharTable.convert(word);
            }
            // 创建词性属性对象：如果未指定词性则默认为nz(其他名词)，否则根据输入创建
            CoreDictionary.Attribute att =
                    natureWithFrequency == null ? new CoreDictionary.Attribute(Nature.nz, 1)
                            : CoreDictionary.Attribute.create(natureWithFrequency);
            // 判断是否包含大写字母
            boolean isLetters = isLetters(word);
            // 处理词语中的‘#’替换空格
            word = getWordBySpace(word);
            String original = null;
            // 如果包含大写字母，保存原始形式并将词语转为小写
            if (isLetters) {
                original = word;
                word = word.toLowerCase();
            }
            if (att == null) {
                return false;
            }
            // 如果双数组Trie树中已包含该词语，则合并属性
            // 这里为什么会双数据结构设计???
            //  dat (DoubleArrayTrie) 主词典::词条具有更高的优先级和权威性,是用于快速查询的主词典结构，查询效率高但修改成本大
            //  trie (BinTrie) 用于处理运行时动态添加的词条,是用于动态插入的临时结构，插入效率高但查询稍慢
            // 父类的 CoreDictionary.Attribute get(String key) 方法逻辑可以体现
            else if (this.dat.containsKey(word)) {
                att.setOriginals(original);
                att = DictionaryAttributeUtil.getAttribute(this.dat.get(word), att);
                this.dat.set(word, att);
                // return true;
            } else {
                // 如果二分Trie树为空则初始化
                if (this.trie == null) {
                    this.trie = new BinTrie();
                }
                // 设置原始词语形式
                att.setOriginals(original);
                // 如果二进制Trie树中包含该词语，则合并属性
                if (this.trie.containsKey(word)) {
                    att = DictionaryAttributeUtil.getAttribute(this.trie.get(word), att);
                }
                // 将词语和属性添加到二进制Trie树中
                this.trie.put(word, att);
                // return true;
            }
            // 如果需要添加到推荐Trie树中，则同步更新SearchService
            if (addToSuggesterTrie) {
                SearchService.put(word, att);
            }
            return true;
        }
    }
}
