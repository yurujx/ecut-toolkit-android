package com.example.webview

import org.json.JSONObject

/**
 * Generates safe, non-blocking (async `fetch`) JavaScript snippets that speak the exact
 * ECUT (`xxdm = 10405`) Zhengfang V-9.0 course selection AJAX protocol (`N253512`).
 *
 * Security & Privacy:
 * - All Kotlin parameters are escaped with `JSONObject.quote(...)` to prevent JS injection.
 * - Never reads or forwards sensitive student PII (`#xh`, `#xm`, `#sjhm`).
 */
object CourseSelectionJsScripts {

    private const val HELPER_FUNCTIONS_JS = """
        function v(id) {
            var el = document.getElementById(id);
            return el ? String(el.value || '') : '';
        }
        function basePath() {
            if (typeof window._path === 'string' && window._path.length > 0) return window._path;
            var p = location.pathname || '';
            var idx = p.toLowerCase().indexOf('/jwglxt');
            return idx >= 0 ? p.substring(0, idx + 7) : '/jwglxt';
        }
        function toFormBody(map) {
            var sp = new URLSearchParams();
            var keys = Object.keys(map || {});
            for (var i = 0; i < keys.length; i++) {
                var k = keys[i];
                var val = map[k];
                if (val === undefined || val === null) continue;
                if (Array.isArray(val)) {
                    for (var j = 0; j < val.length; j++) {
                        sp.append(k, String(val[j]));
                    }
                } else {
                    sp.append(k, String(val));
                }
            }
            return sp.toString();
        }
        function postForm(url, map) {
            return fetch(url, {
                method: 'POST',
                credentials: 'include',
                headers: {
                    'accept': 'application/json, text/javascript, */*; q=0.01',
                    'content-type': 'application/x-www-form-urlencoded;charset=UTF-8',
                    'x-requested-with': 'XMLHttpRequest'
                },
                body: toFormBody(map)
            }).then(function(res) {
                if (res.status === 901 || res.status === 401 || res.status === 403) {
                    throw new Error('HTTP_' + res.status);
                }
                return res.text();
            });
        }
        function safeJsonParse(txt) {
            var t = (txt || '').trim();
            if (!t) return null;
            if (t === '0' || t === '"0"') return 0;
            try { return JSON.parse(t); } catch (e) { return t; }
        }
        function readSearchConditions(keyword, onlyAvailable, clearGradeFilter) {
            var map = {};
            try {
                if (window.jQuery && window.jQuery('#searchBox').length && typeof window.jQuery('#searchBox').searchBox === 'function') {
                    var cond = window.jQuery('#searchBox').searchBox('getConditions');
                    if (cond && typeof cond === 'object') {
                        Object.keys(cond).forEach(function(k) { map[k] = cond[k]; });
                    }
                }
            } catch (e) {}
            if (clearGradeFilter) {
                Object.keys(map).forEach(function(k) {
                    if (k.indexOf('njdm_id_list') === 0) delete map[k];
                });
            }
            Object.keys(map).forEach(function(k) {
                if (k.indexOf('filter_list') === 0) delete map[k];
                if (onlyAvailable && k.indexOf('yl_list') === 0) delete map[k];
            });
            if (keyword && keyword.trim()) {
                map['filter_list[0]'] = keyword.trim();
            }
            if (onlyAvailable) {
                map['yl_list[0]'] = '1';
            }
            return map;
        }
        function buildPartDisplayParams(keyword, onlyAvailable, clearGradeFilter, kspage, jspage) {
            var map = readSearchConditions(keyword, onlyAvailable, clearGradeFilter);
            var extra = {
                rwlx: v('rwlx'), xklc: v('xklc'), xkly: v('xkly'), bklx_id: v('bklx_id'),
                sfkkjyxdxnxq: v('sfkkjyxdxnxq'), kzkcgs: v('kzkcgs'),
                xqh_id: v('xqh_id'), jg_id: v('jg_id_1'), njdm_id_1: v('njdm_id_1'), zyh_id_1: v('zyh_id_1'),
                gnjkxdnj: v('gnjkxdnj'), zyh_id: v('zyh_id'), zyfx_id: v('zyfx_id'), njdm_id: v('njdm_id'),
                bh_id: v('bh_id'), bjgkczxbbjwcx: v('bjgkczxbbjwcx'),
                xbm: v('xbm'), xslbdm: v('xslbdm'), mzm: v('mzm'), xz: v('xz'), ccdm: v('ccdm'),
                xsbj: v('xsbj'), sfkknj: v('sfkknj'), sfkkzy: v('sfkkzy'), kzybkxy: v('kzybkxy'),
                sfznkx: v('sfznkx'), zdkxms: v('zdkxms'), sfkxq: v('sfkxq'), bhbcyxkjxb: v('bhbcyxkjxb'),
                sfkcfx: v('sfkcfx'), kkbk: v('kkbk'), kkbkdj: v('kkbkdj'), bklbkcj: v('bklbkcj'),
                sfkgbcx: v('sfkgbcx'), sfrxtgkcxd: v('sfrxtgkcxd'), xkkz_xh: v('xkkz_xh'),
                tykczgxdcs: v('tykczgxdcs'), xkxnm: v('xkxnm'), xkxqm: v('xkxqm'),
                kklxdm: v('kklxdm'), bbhzxjxb: v('bbhzxjxb'), zxgbxkkg: v('zxgbxkkg'),
                xkkz_id: v('xkkz_id'), rlkz: v('rlkz'), xkzgbj: v('xkzgbj'),
                kspage: String(kspage), jspage: String(jspage)
            };
            if (v('jxbzbkg') === '1') extra.jxbzb = v('jxbzb');
            if (v('jxbzhkg') === '1') extra.zh = v('zh');
            Object.keys(extra).forEach(function(k) { map[k] = extra[k]; });
            return map;
        }
        function buildJxbDetailParams(kchId, cxbj, fxbj) {
            var map = readSearchConditions('', false, true);
            var extra = {
                rwlx: v('rwlx'), xkly: v('xkly'), bklx_id: v('bklx_id'),
                sfkkjyxdxnxq: v('sfkkjyxdxnxq'), kzkcgs: v('kzkcgs'),
                xqh_id: v('xqh_id'), jg_id: v('jg_id_1'), zyh_id: v('zyh_id'), zyfx_id: v('zyfx_id'),
                txbsfrl: v('txbsfrl'), njdm_id: v('njdm_id'), bh_id: v('bh_id'),
                xbm: v('xbm'), xslbdm: v('xslbdm'), mzm: v('mzm'), xz: v('xz'), xkkz_xh: v('xkkz_xh'),
                ccdm: v('ccdm'), xsbj: v('xsbj'), sfkknj: v('sfkknj'), gnjkxdnj: v('gnjkxdnj'),
                sfkkzy: v('sfkkzy'), kzybkxy: v('kzybkxy'), sfznkx: v('sfznkx'), zdkxms: v('zdkxms'),
                sfkxq: v('sfkxq'), bhbcyxkjxb: v('bhbcyxkjxb'), sfkcfx: v('sfkcfx'), bbhzxjxb: v('bbhzxjxb'),
                kkbk: v('kkbk'), kkbkdj: v('kkbkdj'), bklbkcj: v('bklbkcj'),
                xkxnm: v('xkxnm'), xkxqm: v('xkxqm'), xkxskcgskg: v('xkxskcgskg'),
                rlkz: v('rlkz'), cdrlkz: v('cdrlkz'), cxcykclxxskg: v('cxcykclxxskg'),
                rlzlkz: v('rlzlkz'), kklxdm: v('kklxdm'), kch_id: kchId,
                jxbzcxskg: v('jxbzcxskg'), zxgbxkkg: v('zxgbxkkg'),
                xklc: v('xklc'), xkkz_id: v('xkkz_id'),
                cxbj: cxbj || '0', fxbj: fxbj || '0'
            };
            Object.keys(extra).forEach(function(k) { map[k] = extra[k]; });
            return map;
        }
        function buildChoosedParams() {
            return {
                jg_id: v('jg_id_1'), zyh_id: v('zyh_id'), njdm_id: v('njdm_id'),
                zyfx_id: v('zyfx_id'), bh_id: v('bh_id'), xz: v('xz'), ccdm: v('ccdm'),
                xqh_id: v('xqh_id'), xkxnm: v('xkxnm'), xkxqm: v('xkxqm'), xkly: v('xkly')
            };
        }
        function ensureTabHiddenInitialized() {
            if (!v('kklxdm') && v('firstKklxdm')) {
                var setV = function(id, val) { var el = document.getElementById(id); if (el) el.value = val; };
                setV('kklxdm', v('firstKklxdm'));
                setV('kklxmc', v('firstKklxmc'));
                setV('xkkz_id', v('firstXkkzId'));
                setV('njdm_id', v('firstNjdmId'));
                setV('zyh_id', v('firstZyhId'));
                setV('xkkz_xh', v('firstXkkzXh'));
            }
        }
    """

    fun buildFetchSnapshotJs(
        keyword: String,
        onlyAvailableServerSide: Boolean,
        clearGradeFilter: Boolean,
        startPage: Int,
        pageSize: Int,
        isAppendPage: Boolean
    ): String {
        val qKeyword = JSONObject.quote(keyword)
        val endPage = startPage + pageSize - 1
        return """
            (function() {
                $HELPER_FUNCTIONS_JS
                var KEYWORD = $qKeyword;
                var ONLY_AVAIL = $onlyAvailableServerSide;
                var CLEAR_GRADE = $clearGradeFilter;
                var KS_PAGE = $startPage;
                var JS_PAGE = $endPage;
                var PAGE_SIZE = $pageSize;
                var IS_APPEND = $isAppendPage;

                function emit(payload) {
                    try { window.EcutAndroidBridge.onSelectionSnapshotJson(JSON.stringify(payload)); } catch (e) {}
                }

                var path = (location.pathname || '').toLowerCase();
                if (path.indexOf('/xsxk/') < 0) {
                    emit({ meta: {}, tabs: [], courses: [], chosen: [], notice: '尚未进入教务选课页，请点击「拉取数据」自动加载选课系统', sessionExpired: false, isAppendPage: false });
                    return;
                }

                function collectTabs() {
                    var tabs = [];
                    var links = document.querySelectorAll('#nav_tab li a');
                    for (var i = 0; i < links.length; i++) {
                        var a = links[i];
                        var name = (a.textContent || '').replace(/\s+/g, ' ').trim();
                        if (!name) continue;
                        var li = a.parentElement;
                        var active = !!(li && li.className && li.className.indexOf('active') >= 0);
                        tabs.push({
                            index: i,
                            name: name,
                            onclick: a.getAttribute('onclick') || '',
                            active: active
                        });
                    }
                    if (tabs.length === 0 && (v('firstKklxdm') || v('kklxdm'))) {
                        tabs.push({
                            index: 0,
                            name: v('firstKklxmc') || v('kklxmc') || '主修课程',
                            kklxdm: v('firstKklxdm') || v('kklxdm'),
                            xkkzId: v('firstXkkzId') || v('xkkz_id'),
                            njdmId: v('firstNjdmId') || v('njdm_id'),
                            zyhId: v('firstZyhId') || v('zyh_id'),
                            xkkzXh: v('firstXkkzXh') || v('xkkz_xh'),
                            active: true
                        });
                    }
                    return tabs;
                }

                function detectGradeFilterLabel() {
                    try {
                        var pill = document.querySelector('#searchBox a[index^="njdm_id_list_"], .selecteds a[index^="njdm_id_list_"]');
                        if (pill) return (pill.textContent || '').replace(/[×xX]/g, '').replace(/\s+/g, ' ').trim();
                        var cond = readSearchConditions('', false, false);
                        var keys = Object.keys(cond);
                        for (var i = 0; i < keys.length; i++) {
                            if (keys[i].indexOf('njdm_id_list') === 0 && cond[keys[i]]) {
                                return '年级:' + cond[keys[i]];
                            }
                        }
                    } catch (e) {}
                    return '';
                }

                function readMeta(hasMore, loadedEnd, chosenCount) {
                    var yxxfEl = document.getElementById('yxxfs');
                    var yxxfTxt = yxxfEl ? (yxxfEl.textContent || '').trim() : '';
                    return {
                        xkxnm: v('xkxnm'),
                        xkxqm: v('xkxqm'),
                        xkxnmc: v('xkxnmc'),
                        xkxqmc: v('xkxqmc'),
                        xklc: v('xklc'),
                        xklcmc: v('xklcmc'),
                        xkkssj: v('xkkssj'),
                        xkjssj: v('xkjssj'),
                        iskxk: v('iskxk'),
                        isinxksj: v('isinxksj'),
                        sfktk: v('sfktk'),
                        jzxkf: v('jzxkf'),
                        yxxfs: yxxfTxt || v('zxfs') || '0',
                        zxfs: v('zxfs') || '0',
                        xkzgxf: v('xkzgxf'),
                        minCredits: '0',
                        selectedCount: chosenCount,
                        kklxdm: v('kklxdm'),
                        kklxmc: v('kklxmc'),
                        xkkz_id: v('xkkz_id'),
                        xqh_id: v('xqh_id'),
                        kxqxktskg: v('kxqxktskg'),
                        sfkxq: v('sfkxq'),
                        defaultGradeFilter: detectGradeFilterLabel()
                    };
                }

                function groupTmpList(tmpList) {
                    var groups = [];
                    var byKch = {};
                    if (!Array.isArray(tmpList)) return groups;
                    for (var i = 0; i < tmpList.length; i++) {
                        var m = tmpList[i] || {};
                        var kchId = String(m.kch_id || '').trim();
                        if (!kchId) continue;
                        var g = byKch[kchId];
                        if (!g) {
                            g = {
                                kchId: kchId,
                                kch: String(m.kch || ''),
                                name: String(m.kcmc || kchId),
                                credit: String(m.xf || ''),
                                kklxdm: String(m.kklxdm || v('kklxdm') || ''),
                                cxbj: String(m.cxbj || '0'),
                                fxbj: String(m.fxbj || '0'),
                                xxkbj: String(m.xxkbj || '0'),
                                sftj: String(m.sftj || '0'),
                                skeletonClasses: []
                            };
                            byKch[kchId] = g;
                            groups.push(g);
                        }
                        var jxbId = String(m.jxb_id || '').trim();
                        if (jxbId) {
                            var dup = false;
                            for (var j = 0; j < g.skeletonClasses.length; j++) {
                                if (g.skeletonClasses[j].jxbId === jxbId) { dup = true; break; }
                            }
                            if (!dup) {
                                g.skeletonClasses.push({
                                    jxbId: jxbId,
                                    jxbmc: String(m.jxbmc || jxbId),
                                    jxbzls: String(m.jxbzls || '1'),
                                    yxzrs: String(m.yxzrs || '0'),
                                    kklxdm: String(m.kklxdm || ''),
                                    jxbzb: String(m.jxbzb || '')
                                });
                            }
                        }
                    }
                    return groups;
                }

                var waitTries = 0;
                function runWhenReady() {
                    ensureTabHiddenInitialized();
                    var iskxk = v('iskxk');
                    var displayReady = !!document.getElementById('rwlx') || !!document.getElementById('xklcmc') || iskxk !== '1';
                    if (!displayReady && waitTries < 10) {
                        waitTries++;
                        setTimeout(runWhenReady, 350);
                        return;
                    }

                    var p = basePath();
                    var tabs = collectTabs();

                    // Step 1: Fetch chosen list first (updates #jxbzb if needed)
                    var chosenPromise = IS_APPEND
                        ? Promise.resolve(null)
                        : postForm(p + '/xsxk/zzxkyzb_cxZzxkYzbChoosedDisplay.html', buildChoosedParams())
                            .then(function(txt) {
                                var parsed = safeJsonParse(txt);
                                return Array.isArray(parsed) ? parsed : [];
                            })
                            .catch(function() { return []; });

                    chosenPromise.then(function(chosenArr) {
                        if (Array.isArray(chosenArr)) {
                            for (var c = 0; c < chosenArr.length; c++) {
                                if (chosenArr[c] && chosenArr[c].jxbzb) {
                                    var jb = document.getElementById('jxbzb');
                                    if (jb) jb.value = chosenArr[c].jxbzb;
                                    break;
                                }
                            }
                        }
                        var chosenCount = Array.isArray(chosenArr) ? chosenArr.length : 0;

                        if (iskxk !== '1') {
                            emit({
                                meta: readMeta(false, 0, chosenCount),
                                tabs: tabs,
                                courses: [],
                                chosen: chosenArr || [],
                                notice: '当前不在学校自主选课开放时段（可在「捡漏监控」提前配好目标课程）',
                                sessionExpired: false,
                                isAppendPage: false
                            });
                            return;
                        }

                        if (v('isinxksj') === '0' && v('isInylsj') === '0' && v('xksjxskz') === '0') {
                            emit({
                                meta: readMeta(false, 0, chosenCount),
                                tabs: tabs,
                                courses: [],
                                chosen: chosenArr || [],
                                notice: '当前时间不可选课，请留意本轮选课起止时间',
                                sessionExpired: false,
                                isAppendPage: false
                            });
                            return;
                        }

                        var reqParams = buildPartDisplayParams(KEYWORD, ONLY_AVAIL, CLEAR_GRADE, KS_PAGE, JS_PAGE);
                        return postForm(p + '/xsxk/zzxkyzb_cxZzxkYzbPartDisplay.html', reqParams).then(function(txt) {
                            var rst = safeJsonParse(txt);
                            if (rst === 0 || rst === '0') {
                                emit({
                                    meta: readMeta(false, 0, chosenCount),
                                    tabs: tabs,
                                    courses: [],
                                    chosen: chosenArr || [],
                                    notice: '选课会话已超时(JS-2)，正在刷新选课页…',
                                    sessionExpired: true,
                                    isAppendPage: IS_APPEND
                                });
                                return;
                            }
                            if (rst && rst.flag === '0') {
                                emit({
                                    meta: readMeta(false, 0, chosenCount),
                                    tabs: tabs,
                                    courses: [],
                                    chosen: chosenArr || [],
                                    notice: String(rst.msg || '当前无法查询可选课程'),
                                    sessionExpired: false,
                                    isAppendPage: IS_APPEND
                                });
                                return;
                            }
                            var tmpList = (rst && Array.isArray(rst.tmpList)) ? rst.tmpList : [];
                            var groups = groupTmpList(tmpList);
                            var hasMore = false;
                            if (tmpList.length > 0) {
                                var ksRow = parseInt(tmpList[0].kcrow || '0', 10);
                                var jsRow = parseInt(tmpList[tmpList.length - 1].kcrow || '0', 10);
                                if (!isNaN(ksRow) && !isNaN(jsRow) && (jsRow - ksRow + 1) >= PAGE_SIZE) {
                                    hasMore = true;
                                } else if (groups.length >= PAGE_SIZE) {
                                    hasMore = true;
                                }
                            }
                            var gradeLabel = detectGradeFilterLabel();
                            var notice = '';
                            if (groups.length === 0 && !IS_APPEND) {
                                if (KEYWORD && KEYWORD.trim()) {
                                    notice = '未搜索到匹配「' + KEYWORD.trim() + '」的可选课程';
                                } else if (ONLY_AVAIL) {
                                    notice = '当前分类下暂无有余量的课程，可关闭「仅看有余量」查看已满课程并加入捡漏';
                                } else if (gradeLabel && !CLEAR_GRADE) {
                                    notice = '该类型暂无可选课程（页面默认筛选了「' + gradeLabel + '」，可点击上方「不限年级」尝试跨年级查询）';
                                } else {
                                    notice = '该类型无可选课程（可能当前分类已修满或本轮暂无开放课程）';
                                }
                            }
                            emit({
                                meta: readMeta(hasMore, JS_PAGE, chosenCount),
                                tabs: tabs,
                                courses: groups,
                                chosen: chosenArr || [],
                                notice: notice,
                                sessionExpired: false,
                                hasMore: hasMore,
                                loadedPageEnd: JS_PAGE,
                                isAppendPage: IS_APPEND
                            });
                        });
                    }).catch(function(err) {
                        var msg = (err && err.message) ? err.message : '网络异常';
                        var expired = msg.indexOf('HTTP_901') >= 0 || msg.indexOf('HTTP_401') >= 0 || msg.indexOf('HTTP_403') >= 0;
                        emit({
                            meta: readMeta(false, 0, 0),
                            tabs: tabs,
                            courses: [],
                            chosen: [],
                            notice: expired ? '教务登录会话已过期，请重新登录教务系统' : ('拉取选课数据失败: ' + msg),
                            sessionExpired: expired,
                            isAppendPage: IS_APPEND
                        });
                    });
                }

                runWhenReady();
            })();
        """.trimIndent()
    }

    fun buildSwitchTabJs(
        tabIndex: Int,
        tabName: String,
        kklxdm: String,
        xkkzId: String,
        njdmId: String,
        zyhId: String,
        xkkzXh: String
    ): String {
        val qName = JSONObject.quote(tabName)
        val qKklx = JSONObject.quote(kklxdm)
        val qXkkz = JSONObject.quote(xkkzId)
        val qNj = JSONObject.quote(njdmId)
        val qZyh = JSONObject.quote(zyhId)
        val qXh = JSONObject.quote(xkkzXh)
        return """
            (function() {
                $HELPER_FUNCTIONS_JS
                try {
                    var setV = function(id, val) { var el = document.getElementById(id); if (el) el.value = val; };
                    var links = document.querySelectorAll('#nav_tab li a');
                    for (var i = 0; i < links.length; i++) {
                        if (links[i].parentElement) {
                            if (i === $tabIndex) links[i].parentElement.classList.add('active');
                            else links[i].parentElement.classList.remove('active');
                        }
                    }
                    if ($qKklx) setV('kklxdm', $qKklx);
                    if ($qName) setV('kklxmc', $qName);
                    if ($qXkkz) setV('xkkz_id', $qXkkz);
                    if ($qNj) setV('njdm_id', $qNj);
                    if ($qZyh) setV('zyh_id', $qZyh);
                    if ($qXh) setV('xkkz_xh', $qXh);

                    var p = basePath();
                    postForm(p + '/xsxk/zzxkyzb_cxZzxkYzbDisplay.html', {
                        xkkz_id: v('xkkz_id'),
                        xszxzt: v('xszxzt'),
                        kklxdm: v('kklxdm'),
                        njdm_id: v('njdm_id'),
                        zyh_id: v('zyh_id'),
                        kspage: '0',
                        jspage: '0'
                    }).then(function(html) {
                        if (window.jQuery && window.jQuery('#displayBox').length) {
                            window.jQuery('#displayBox').html(html);
                        } else {
                            var box = document.getElementById('displayBox');
                            if (box) box.innerHTML = html;
                        }
                        window.EcutAndroidBridge.onSelectionActionResult('tab_switched', '', '', true, $qName, -1);
                    }).catch(function(err) {
                        window.EcutAndroidBridge.onSelectionActionResult('tab_switched', '', '', false, '切换分类失败: ' + (err && err.message ? err.message : '网络异常'), -1);
                    });
                } catch (e) {
                    window.EcutAndroidBridge.onSelectionActionResult('tab_switched', '', '', false, '切换分类异常: ' + e.message, -1);
                }
            })();
        """.trimIndent()
    }

    fun buildFetchCourseDetailsJs(kchId: String, cxbj: String, fxbj: String): String {
        val qKch = JSONObject.quote(kchId)
        val qCx = JSONObject.quote(cxbj)
        val qFx = JSONObject.quote(fxbj)
        return """
            (function() {
                $HELPER_FUNCTIONS_JS
                ensureTabHiddenInitialized();
                var kchId = $qKch;
                var p = basePath();
                var params = buildJxbDetailParams(kchId, $qCx, $qFx);
                postForm(p + '/xsxk/zzxkyzbjk_cxJxbWithKchZzxkYzb.html', params).then(function(txt) {
                    var parsed = safeJsonParse(txt);
                    if (parsed === 0 || parsed === '0') {
                        window.EcutAndroidBridge.onSelectionCourseDetailsJson(kchId, JSON.stringify({ items: [], sessionExpired: true }));
                        return;
                    }
                    var items = Array.isArray(parsed) ? parsed : [];
                    window.EcutAndroidBridge.onSelectionCourseDetailsJson(kchId, JSON.stringify({ items: items, sessionExpired: false }));
                }).catch(function(err) {
                    window.EcutAndroidBridge.onSelectionCourseDetailsJson(kchId, JSON.stringify({
                        items: [],
                        sessionExpired: false,
                        error: (err && err.message) ? err.message : '网络异常'
                    }));
                });
            })();
        """.trimIndent()
    }

    fun buildDirectSelectJs(
        kchId: String,
        jxbId: String,
        doJxbId: String,
        kcmcLabel: String,
        cxbj: String,
        xxkbj: String,
        kklxdm: String,
        skipConflictCheck: Boolean
    ): String {
        val qKch = JSONObject.quote(kchId)
        val qJxb = JSONObject.quote(jxbId)
        val qDoJxb = JSONObject.quote(doJxbId)
        val qKcmc = JSONObject.quote(kcmcLabel)
        val qCx = JSONObject.quote(cxbj)
        val qXxk = JSONObject.quote(xxkbj)
        val qKklx = JSONObject.quote(kklxdm)
        return """
            (function() {
                $HELPER_FUNCTIONS_JS
                ensureTabHiddenInitialized();
                var p = basePath();
                var kchId = $qKch;
                var jxbId = $qJxb;
                var doJxbId = $qDoJxb;
                var skipConflict = $skipConflictCheck;

                function doSave() {
                    var rlkz = v('rlkz');
                    var cdrlkz = v('cdrlkz');
                    var rlzlkz = v('rlzlkz');
                    var sxbj = (rlkz === '1' || cdrlkz === '1' || rlzlkz === '1') ? '1' : '0';
                    var kklxVal = $qKklx || v('kklxdm');
                    postForm(p + '/xsxk/zzxkyzbjk_xkBcZyZzxkYzb.html', {
                        jxb_ids: doJxbId,
                        kch_id: kchId,
                        kcmc: $qKcmc,
                        rwlx: v('rwlx'),
                        rlkz: rlkz,
                        cdrlkz: cdrlkz,
                        rlzlkz: rlzlkz,
                        sxbj: sxbj,
                        xxkbj: $qXxk || '0',
                        qz: '0',
                        cxbj: $qCx || '0',
                        xkkz_id: v('xkkz_id'),
                        njdm_id: v('njdm_id'),
                        zyh_id: v('zyh_id'),
                        kklxdm: kklxVal,
                        xklc: v('xklc'),
                        xkxnm: v('xkxnm'),
                        xkxqm: v('xkxqm'),
                        jcxx_id: ''
                    }).then(function(txt) {
                        var parsed = safeJsonParse(txt);
                        if (parsed && typeof parsed === 'object') {
                            var flg = String(parsed.flag || '');
                            var msg = String(parsed.msg || '');
                            var payload = JSON.stringify({ flag: flg, msg: msg });
                            var ok = (flg === '1' || flg === '3' || flg === '6');
                            window.EcutAndroidBridge.onSelectionActionResult('select', kchId, jxbId, ok, payload, -1);
                        } else {
                            window.EcutAndroidBridge.onSelectionActionResult('select', kchId, jxbId, false, JSON.stringify({ flag: '0', msg: String(parsed || '教务未返回有效选课结果') }), -1);
                        }
                    }).catch(function(err) {
                        window.EcutAndroidBridge.onSelectionActionResult('select', kchId, jxbId, false, JSON.stringify({ flag: '0', msg: '选课请求失败: ' + (err && err.message ? err.message : '网络异常') }), -1);
                    });
                }

                if (!skipConflict && (v('sfyxsksjct') === '1' || v('tbtkxqxktskg') === '1')) {
                    postForm(p + '/xsxk/zzxkyzb_cxCtKcZyZzxkYzb.html', {
                        jxb_ids: doJxbId,
                        xkxnm: v('xkxnm'),
                        xkxqm: v('xkxqm'),
                        kch_id: kchId,
                        sfyxsksjct: v('sfyxsksjct')
                    }).then(function(txt) {
                        var data = safeJsonParse(txt);
                        if (!data || String(data.flag || '1') === '1') {
                            doSave();
                        } else if (data.flag === '2') {
                            window.EcutAndroidBridge.onSelectionActionResult('conflict_confirm', kchId, jxbId, false, '当前教学班与「' + (data.msg || '已选课程') + '」上课时间冲突，仍要继续选课吗？', -1);
                        } else if (data.flag === '3') {
                            window.EcutAndroidBridge.onSelectionActionResult('conflict_confirm', kchId, jxbId, false, '当前教学班与其他已选课程存在同半天跨校区上课情况，仍要继续选课吗？', -1);
                        } else if (data.flag === '4') {
                            window.EcutAndroidBridge.onSelectionActionResult('conflict_confirm', kchId, jxbId, false, '当前教学班与「' + (data.msg || '已选课程') + '」时间冲突且存在同半天跨校区上课，仍要继续选课吗？', -1);
                        } else {
                            window.EcutAndroidBridge.onSelectionActionResult('select', kchId, jxbId, false, JSON.stringify({ flag: '0', msg: String(data.msg || '教务冲突校验未通过') }), -1);
                        }
                    }).catch(function() {
                        doSave();
                    });
                } else {
                    doSave();
                }
            })();
        """.trimIndent()
    }

    fun buildDirectDropJs(
        kchId: String,
        jxbId: String,
        doJxbId: String,
        jxbzls: Int,
        xkkzId: String,
        kklxdm: String
    ): String {
        val qKch = JSONObject.quote(kchId)
        val qJxb = JSONObject.quote(jxbId)
        val qDoJxb = JSONObject.quote(doJxbId)
        val qXkkz = JSONObject.quote(xkkzId)
        val qKklx = JSONObject.quote(kklxdm)
        return """
            (function() {
                $HELPER_FUNCTIONS_JS
                ensureTabHiddenInitialized();
                var p = basePath();
                var kchId = $qKch;
                var jxbId = $qJxb;
                var doJxbId = $qDoJxb;
                var jxbzls = $jxbzls;

                function performDrop(allIdsCsv) {
                    postForm(p + '/xsxk/zzxkyzb_tuikBcZzxkYzb.html', {
                        kch_id: kchId,
                        jxb_ids: allIdsCsv,
                        xkxnm: v('xkxnm'),
                        xkxqm: v('xkxqm'),
                        txbsfrl: v('txbsfrl') || '0'
                    }).then(function(txt) {
                        var cleaned = String(txt || '').trim().replace(/^"|"$/g, '');
                        window.EcutAndroidBridge.onSelectionActionResult('drop', kchId, jxbId, cleaned === '1', cleaned, -1);
                    }).catch(function(err) {
                        window.EcutAndroidBridge.onSelectionActionResult('drop', kchId, jxbId, false, '退课请求失败: ' + (err && err.message ? err.message : '网络异常'), -1);
                    });
                }

                if (jxbzls > 1) {
                    postForm(p + '/xsxk/zzxkyzb_cxZkcZzxkYzb.html', {
                        jxb_ids: jxbId,
                        xkkz_id: $qXkkz || v('xkkz_id'),
                        bklx_id: v('bklx_id'),
                        kklxdm: $qKklx || v('kklxdm'),
                        xklc: v('xklc'),
                        rlkz: v('rlkz'),
                        zyh_id: v('zyh_id'),
                        njdm_id: v('njdm_id')
                    }).then(function(txt) {
                        var ids = [doJxbId];
                        var parsed = safeJsonParse(txt);
                        if (Array.isArray(parsed)) {
                            for (var i = 0; i < parsed.length; i++) {
                                if (parsed[i] && parsed[i].do_jxb_id) {
                                    ids.push(String(parsed[i].do_jxb_id));
                                }
                            }
                        }
                        performDrop(ids.join(','));
                    }).catch(function() {
                        performDrop(doJxbId);
                    });
                } else {
                    performDrop(doJxbId);
                }
            })();
        """.trimIndent()
    }

    /**
     * Fast, non-blocking Zhengfang V-9.0 API grabber step.
     * Checks chosen courses first, then resolves `kch_id` via `PartDisplay`, fetches live capacity
     * via `cxJxbWithKchZzxkYzb`, and submits directly via `xkBcZyZzxkYzb` when seats open.
     */
    fun buildApiGrabStepJs(targetsJson: String, clearGradeFilter: Boolean): String {
        val escapedTargets = JSONObject.quote(targetsJson)
        return """
            (function() {
                $HELPER_FUNCTIONS_JS
                if (window.__ecutGrabInFlight) return;
                var path = (location.pathname || '').toLowerCase();
                if (path.indexOf('/xsxk/') < 0) {
                    window.EcutAndroidBridge.onBridgeLog('当前页面非教务选课页，正在等待进入自主选课…', 'warn', '');
                    return;
                }
                ensureTabHiddenInitialized();
                if (v('iskxk') !== '1' || v('isinxksj') === '0') {
                    window.EcutAndroidBridge.onBridgeLog('当前不在选课开放时段，继续待命轮询…', 'info', '');
                    return;
                }

                window.__ecutGrabInFlight = true;
                var CLEAR_GRADE = $clearGradeFilter;
                var p = basePath();
                var targets = [];
                try { targets = JSON.parse($escapedTargets) || []; } catch (e) {}

                function cleanText(raw) {
                    return String(raw || '').replace(/<br\s*\/?>/gi, ' ').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim();
                }

                function matchesFilters(item, tg) {
                    var js = String(item.jsxx || '');
                    var sksj = cleanText(item.sksj || '');
                    var tf = tg.teacherFilters || [];
                    for (var i = 0; i < tf.length; i++) {
                        if (tf[i] && js.toLowerCase().indexOf(String(tf[i]).toLowerCase()) < 0) return false;
                    }
                    var tm = tg.timeFilters || [];
                    for (var j = 0; j < tm.length; j++) {
                        if (tm[j] && sksj.toLowerCase().indexOf(String(tm[j]).toLowerCase()) < 0) return false;
                    }
                    return true;
                }

                function submitFound(courseMeta, jxb, tgCode) {
                    var rlkz = v('rlkz');
                    var cdrlkz = v('cdrlkz');
                    var rlzlkz = v('rlzlkz');
                    var sxbj = (rlkz === '1' || cdrlkz === '1' || rlzlkz === '1') ? '1' : '0';
                    var kcmcLabel = '(' + (courseMeta.kch || '') + ')' + (courseMeta.kcmc || '') + ' - ' + (courseMeta.xf || '') + ' 学分';
                    window.EcutAndroidBridge.onBridgeLog(
                        '发现余量 ' + jxb.yxzrs + '/' + jxb.jxbrl + ' [' + (courseMeta.kcmc || tgCode) + ' ' + (jxb.jxbmc || '') + ']，直连提交选课…',
                        'success',
                        tgCode
                    );
                    return postForm(p + '/xsxk/zzxkyzbjk_xkBcZyZzxkYzb.html', {
                        jxb_ids: String(jxb.do_jxb_id || ''),
                        kch_id: String(courseMeta.kch_id || ''),
                        kcmc: kcmcLabel,
                        rwlx: v('rwlx'),
                        rlkz: rlkz,
                        cdrlkz: cdrlkz,
                        rlzlkz: rlzlkz,
                        sxbj: sxbj,
                        xxkbj: String(courseMeta.xxkbj || '0'),
                        qz: '0',
                        cxbj: String(courseMeta.cxbj || '0'),
                        xkkz_id: v('xkkz_id'),
                        njdm_id: v('njdm_id'),
                        zyh_id: v('zyh_id'),
                        kklxdm: String(courseMeta.kklxdm || v('kklxdm')),
                        xklc: v('xklc'),
                        xkxnm: v('xkxnm'),
                        xkxqm: v('xkxqm'),
                        jcxx_id: ''
                    }).then(function(txt) {
                        var res = safeJsonParse(txt);
                        if (res && (res.flag === '1' || res.flag === '3' || res.flag === '6')) {
                            window.EcutAndroidBridge.onGrabSuccessJs(tgCode, '直连选课成功：' + (courseMeta.kcmc || tgCode));
                            return true;
                        } else if (res && res.flag === '-1') {
                            window.EcutAndroidBridge.onBridgeLog('名额瞬间被抢满：' + (courseMeta.kcmc || tgCode) + '，继续监控…', 'warn', tgCode);
                        } else {
                            window.EcutAndroidBridge.onBridgeLog('提交未通过 [' + (courseMeta.kcmc || tgCode) + ']：' + (res && res.msg ? res.msg : '未知返回'), 'warn', tgCode);
                        }
                        return false;
                    });
                }

                postForm(p + '/xsxk/zzxkyzb_cxZzxkYzbChoosedDisplay.html', buildChoosedParams())
                    .then(function(txt) {
                        var chosen = safeJsonParse(txt);
                        var chosenArr = Array.isArray(chosen) ? chosen : [];
                        var remaining = [];
                        for (var t = 0; t < targets.length; t++) {
                            var tg = targets[t];
                            var codeLow = String(tg.code || '').trim().toLowerCase();
                            if (!codeLow) continue;
                            var already = false;
                            for (var c = 0; c < chosenArr.length; c++) {
                                var ch = chosenArr[c] || {};
                                var hay = (String(ch.kch || '') + ' ' + String(ch.kcmc || '') + ' ' + String(ch.jxbmc || '')).toLowerCase();
                                if (hay.indexOf(codeLow) >= 0) {
                                    already = true;
                                    window.EcutAndroidBridge.onGrabSuccessJs(tg.code, '已在已选课程列表中检测到「' + (ch.kcmc || tg.code) + '」');
                                    break;
                                }
                            }
                            if (!already) remaining.push(tg);
                        }

                        var chain = Promise.resolve();
                        remaining.forEach(function(tg) {
                            chain = chain.then(function() {
                                var code = String(tg.code || '').trim();
                                var req = buildPartDisplayParams(code, false, CLEAR_GRADE, 1, 15);
                                return postForm(p + '/xsxk/zzxkyzb_cxZzxkYzbPartDisplay.html', req).then(function(partTxt) {
                                    var rst = safeJsonParse(partTxt);
                                    if (rst === 0 || rst === '0') {
                                        window.EcutAndroidBridge.onBridgeLog('教务选课会话超时(JS-2)，正在自动重载选课页…', 'warn', code);
                                        window.EcutAndroidBridge.onSelectionActionResult('session_expired', '', '', false, 'JS-2', -1);
                                        return;
                                    }
                                    var list = (rst && Array.isArray(rst.tmpList)) ? rst.tmpList : [];
                                    if (!list.length) {
                                        window.EcutAndroidBridge.onBridgeLog('未查到候选课程：' + code, 'info', code);
                                        return;
                                    }
                                    // Deduplicate by kch_id, inspect at most 3 courses per target per cycle
                                    var seenKch = {};
                                    var kchList = [];
                                    for (var i = 0; i < list.length && kchList.length < 3; i++) {
                                        var row = list[i];
                                        if (row && row.kch_id && !seenKch[row.kch_id]) {
                                            seenKch[row.kch_id] = true;
                                            kchList.push(row);
                                        }
                                    }
                                    var inner = Promise.resolve(false);
                                    kchList.forEach(function(courseRow) {
                                        inner = inner.then(function(alreadyPicked) {
                                            if (alreadyPicked) return true;
                                            var dParams = buildJxbDetailParams(courseRow.kch_id, courseRow.cxbj || '0', courseRow.fxbj || '0');
                                            return postForm(p + '/xsxk/zzxkyzbjk_cxJxbWithKchZzxkYzb.html', dParams).then(function(dTxt) {
                                                var details = safeJsonParse(dTxt);
                                                if (details === 0 || details === '0') {
                                                    window.EcutAndroidBridge.onSelectionActionResult('session_expired', '', '', false, 'JS-1', -1);
                                                    return false;
                                                }
                                                if (!Array.isArray(details) || !details.length) return false;
                                                var fullNote = '';
                                                for (var k = 0; k < details.length; k++) {
                                                    var jxb = details[k];
                                                    if (!matchesFilters(jxb, tg)) continue;
                                                    var curN = parseInt(jxb.yxzrs || '0', 10);
                                                    var capN = parseInt(jxb.jxbrl || '0', 10);
                                                    var zls = parseInt(courseRow.jxbzls || '1', 10);
                                                    if (zls > 1) {
                                                        window.EcutAndroidBridge.onBridgeLog('「' + courseRow.kcmc + '」含父子教学班，请前往选课原页手动选择实验/子班', 'warn', code);
                                                        continue;
                                                    }
                                                    if ((capN === 0 || curN < capN) && jxb.do_jxb_id) {
                                                        return submitFound(courseRow, jxb, code);
                                                    } else {
                                                        fullNote = curN + '/' + capN;
                                                    }
                                                }
                                                if (fullNote) {
                                                    window.EcutAndroidBridge.onBridgeLog('[' + (courseRow.kcmc || code) + '] 暂无余量 (' + fullNote + ')', 'info', code);
                                                }
                                                return false;
                                            });
                                        });
                                    });
                                    return inner;
                                });
                            });
                        });
                        return chain;
                    })
                    .catch(function(err) {
                        window.EcutAndroidBridge.onBridgeLog('API 捡漏轮询异常: ' + (err && err.message ? err.message : '网络异常'), 'error', '');
                    })
                    .then(function() {
                        window.__ecutGrabInFlight = false;
                    });
            })();
        """.trimIndent()
    }
}
