package com.example.webview

import com.example.data.local.PingjiaoCourseItem
import com.example.data.local.PingjiaoFormDetail
import org.json.JSONArray
import org.json.JSONObject

/**
 * Native Zhengfang `N401605` teaching evaluation AJAX script builders.
 * Every request strictly passes `gnmkdm=N401605` in BOTH URL query and POST body
 * to prevent Zhengfang HTTP 911 ("无功能代码") rejections.
 */
object PingjiaoJsScripts {

    const val GNMKDM = "N401605"

    fun buildFetchListAndStatsJs(baseUrl: String): String {
        val cleanBase = baseUrl.trimEnd('/')
        val listUrl = "$cleanBase/xspjgl/xspj_cxXspjIndex.html?doType=query&gnmkdm=$GNMKDM"
        val statsUrl = "$cleanBase/xspjgl/xspj_cxXspjqk.html?gnmkdm=$GNMKDM"
        return """
            (function() {
                try {
                    var listParams = new URLSearchParams();
                    listParams.set('gnmkdm', '$GNMKDM');
                    listParams.set('queryModel.showCount', '200');
                    listParams.set('queryModel.currentPage', '1');
                    listParams.set('queryModel.sortName', '');
                    listParams.set('queryModel.sortOrder', 'asc');
                    listParams.set('time', String(Date.now()));

                    var statsParams = new URLSearchParams();
                    statsParams.set('gnmkdm', '$GNMKDM');

                    var hdrs = {
                        'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8',
                        'X-Requested-With': 'XMLHttpRequest',
                        'Accept': 'application/json, text/javascript, */*; q=0.01'
                    };

                    Promise.all([
                        fetch(${JSONObject.quote(listUrl)}, {
                            method: 'POST',
                            credentials: 'include',
                            headers: hdrs,
                            body: listParams.toString()
                        }).then(function(r) {
                            return r.text().then(function(t) { return { status: r.status, text: t }; });
                        }),
                        fetch(${JSONObject.quote(statsUrl)}, {
                            method: 'POST',
                            credentials: 'include',
                            headers: hdrs,
                            body: statsParams.toString()
                        }).then(function(r) {
                            return r.text().then(function(t) { return { status: r.status, text: t }; });
                        }).catch(function() { return { status: 0, text: '' }; })
                    ]).then(function(resArr) {
                        var listRes = resArr[0];
                        var statsRes = resArr[1];
                        if (listRes.status === 911 || listRes.status === 401 || listRes.status === 403) {
                            window.EcutAndroidBridge.onPingjiaoResult('评教权限校验未通过 (HTTP ' + listRes.status + ')，请重新进入评教页', 0);
                            return;
                        }
                        var trimmed = (listRes.text || '').trim();
                        if (!trimmed || (trimmed[0] !== '{' && trimmed[0] !== '[')) {
                            window.EcutAndroidBridge.onPingjiaoResult('当前暂无评教列表数据或未到评教开放时间', 0);
                            return;
                        }
                        var parsed = JSON.parse(trimmed);
                        var items = Array.isArray(parsed) ? parsed : (parsed.items || parsed.rows || []);
                        var stats = null;
                        try {
                            var stTxt = (statsRes.text || '').trim();
                            if (stTxt && stTxt[0] === '{') stats = JSON.parse(stTxt);
                        } catch (e) {}
                        window.EcutAndroidBridge.onPingjiaoListJson(JSON.stringify({
                            items: items,
                            stats: stats
                        }));
                    }).catch(function(err) {
                        window.EcutAndroidBridge.onPingjiaoResult('拉取评教列表失败: ' + (err && err.message ? err.message : String(err)), 0);
                    });
                } catch (e) {
                    window.EcutAndroidBridge.onPingjiaoResult('拉取评教列表异常: ' + e.message, 0);
                }
            })();
        """.trimIndent()
    }

    fun buildFetchFormDisplayJs(baseUrl: String, item: PingjiaoCourseItem): String {
        val cleanBase = baseUrl.trimEnd('/')
        val displayUrl = "$cleanBase/xspjgl/xspj_cxXspjDisplay.html?gnmkdm=$GNMKDM"
        val itemJson = JSONObject()
            .put("id", item.id)
            .put("courseName", item.courseName)
            .put("teacherName", item.teacherName)
            .put("jxb_id", item.jxbId)
            .put("kch_id", item.kchId)
            .put("xsdm", item.xsdm)
            .put("jgh_id", item.jghId)
            .put("tjzt", item.tjzt)
            .put("pjmbmcb_id", item.pjmbmcbId)
            .put("sfcjlrjs", item.sfcjlrjs)
            .put("isSubmitted", item.isSubmitted)
            .toString()

        return """
            (function() {
                try {
                    var meta = $itemJson;
                    var params = new URLSearchParams();
                    params.set('gnmkdm', '$GNMKDM');
                    if (meta.jxb_id) params.set('jxb_id', meta.jxb_id);
                    if (meta.kch_id) params.set('kch_id', meta.kch_id);
                    if (meta.xsdm) params.set('xsdm', meta.xsdm);
                    if (meta.jgh_id) params.set('jgh_id', meta.jgh_id);
                    params.set('tjzt', meta.tjzt || '0');
                    if (meta.pjmbmcb_id) params.set('pjmbmcb_id', meta.pjmbmcb_id);
                    params.set('sfcjlrjs', meta.sfcjlrjs || '1');

                    fetch(${JSONObject.quote(displayUrl)}, {
                        method: 'POST',
                        credentials: 'include',
                        headers: {
                            'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8',
                            'X-Requested-With': 'XMLHttpRequest'
                        },
                        body: params.toString()
                    }).then(function(r) {
                        return r.text().then(function(t) { return { status: r.status, text: t }; });
                    }).then(function(res) {
                        if (res.status >= 400 || res.status === 911) {
                            window.EcutAndroidBridge.onPingjiaoFormJson(JSON.stringify({
                                courseId: meta.id,
                                courseName: meta.courseName,
                                teacherName: meta.teacherName,
                                isSubmitted: meta.isSubmitted,
                                questions: [],
                                hiddenFields: {},
                                warningMessage: '教务系统返回 HTTP ' + res.status + '，请重试或点击打开原网页'
                            }));
                            return;
                        }
                        var doc = new DOMParser().parseFromString(res.text || '', 'text/html');
                        var hiddenFields = {};
                        var hiddens = doc.querySelectorAll('input[type="hidden"]');
                        for (var h = 0; h < hiddens.length; h++) {
                            var hn = hiddens[h].getAttribute('name') || hiddens[h].getAttribute('id') || '';
                            if (hn) hiddenFields[hn] = hiddens[h].value || '';
                        }

                        var radios = doc.querySelectorAll('input.radio-pjf, input[type="radio"]');
                        var groupOrder = [];
                        var groupMap = {};
                        for (var i = 0; i < radios.length; i++) {
                            var r = radios[i];
                            var name = r.getAttribute('name') || ('q_' + i);
                            if (!groupMap[name]) {
                                groupMap[name] = [];
                                groupOrder.push(name);
                            }
                            groupMap[name].push(r);
                        }

                        function inferScore(el, labelText, optIdx, totalOpts) {
                            var attrs = ['data-dyf', 'data-fz', 'data-score', 'data-pfz'];
                            for (var a = 0; a < attrs.length; a++) {
                                var v = parseFloat(el.getAttribute(attrs[a]) || '');
                                if (!isNaN(v)) return v;
                            }
                            var m = (labelText || '').match(/(\d+(?:\.\d+)?)\s*分?/);
                            if (m) return parseFloat(m[1]);
                            if (labelText.indexOf('优秀') >= 0 || labelText.indexOf('非常满意') >= 0) return 100;
                            if (labelText.indexOf('良好') >= 0 || labelText.indexOf('满意') >= 0) return 85;
                            if (labelText.indexOf('中等') >= 0 || labelText.indexOf('一般') >= 0) return 75;
                            if (labelText.indexOf('基本合格') >= 0 || labelText.indexOf('及格') >= 0) return 60;
                            if (labelText.indexOf('合格') >= 0) return 65;
                            if (labelText.indexOf('不合格') >= 0 || labelText.indexOf('不满意') >= 0) return 50;
                            return Math.max(60, 100 - optIdx * 10);
                        }

                        var questions = [];
                        for (var g = 0; g < groupOrder.length; g++) {
                            var rName = groupOrder[g];
                            var rEls = groupMap[rName];
                            var first = rEls[0];
                            var tr = first.closest('tr');
                            var table = first.closest('table');

                            var title = '';
                            if (tr) {
                                var firstTd = tr.querySelector('td');
                                if (firstTd) title = (firstTd.textContent || '').replace(/\s+/g, ' ').trim();
                            }
                            var catTitle = '';
                            if (table) {
                                var th = table.querySelector('thead th, caption, .panel-title');
                                if (th) catTitle = (th.textContent || '').replace(/\s+/g, ' ').trim();
                            }
                            var weight = 0;
                            var wStr = (tr && (tr.getAttribute('data-qz') || tr.getAttribute('qz'))) ||
                                (table && (table.getAttribute('data-qz') || table.getAttribute('qz'))) ||
                                (first.getAttribute('data-qz')) || '';
                            if (!wStr && table) {
                                var qzIn = table.querySelector('input[name*="qz"], input[data-qz]');
                                if (qzIn) wStr = qzIn.value || qzIn.getAttribute('data-qz') || '';
                            }
                            if (wStr) {
                                var wParsed = parseFloat(wStr);
                                if (!isNaN(wParsed) && wParsed > 0) weight = wParsed;
                            }

                            var options = [];
                            var selectedIdx = -1;
                            for (var o = 0; o < rEls.length; o++) {
                                var el = rEls[o];
                                var lbl = '';
                                var parentLabel = el.closest('label');
                                if (parentLabel) {
                                    lbl = (parentLabel.textContent || '').replace(/\s+/g, ' ').trim();
                                } else if (el.nextSibling && el.nextSibling.textContent) {
                                    lbl = el.nextSibling.textContent.replace(/\s+/g, ' ').trim();
                                }
                                if (!lbl) lbl = '档位 ' + (o + 1);
                                if (el.checked) selectedIdx = o;
                                options.push({
                                    value: el.value || '',
                                    label: lbl,
                                    score: inferScore(el, lbl, o, rEls.length),
                                    pfdjdmxmbId: el.getAttribute('data-pfdjdmxmb_id') || el.value || '',
                                    pfdjdmbId: el.getAttribute('data-pfdjdmb_id') || ''
                                });
                            }

                            questions.push({
                                title: title || ('评价指标 ' + (g + 1)),
                                categoryTitle: catTitle,
                                radioName: rName,
                                weight: weight,
                                options: options,
                                selectedIndex: selectedIdx
                            });
                        }

                        var ta = doc.querySelector('textarea[name="py"], textarea');
                        var commentName = ta ? (ta.getAttribute('name') || 'py') : 'py';
                        var commentVal = ta ? (ta.value || ta.textContent || '').trim() : '';

                        window.EcutAndroidBridge.onPingjiaoFormJson(JSON.stringify({
                            courseId: meta.id,
                            courseName: meta.courseName,
                            teacherName: meta.teacherName,
                            isSubmitted: meta.isSubmitted || (hiddenFields['tjzt'] === '1'),
                            commentFieldName: commentName,
                            comment: commentVal,
                            questions: questions,
                            hiddenFields: hiddenFields,
                            warningMessage: questions.length === 0 ? '未解析到客观评价题，可能是特殊问卷模板，可点右上角在原网页完成' : ''
                        }));
                    }).catch(function(err) {
                        window.EcutAndroidBridge.onPingjiaoFormJson(JSON.stringify({
                            courseId: meta.id,
                            courseName: meta.courseName,
                            teacherName: meta.teacherName,
                            isSubmitted: meta.isSubmitted,
                            questions: [],
                            hiddenFields: {},
                            warningMessage: '加载评价问卷失败: ' + (err && err.message ? err.message : String(err))
                        }));
                    });
                } catch (e) {
                    window.EcutAndroidBridge.onPingjiaoResult('加载评教问卷异常: ' + e.message, 0);
                }
            })();
        """.trimIndent()
    }

    fun buildSubmitOrSaveJs(
        baseUrl: String,
        item: PingjiaoCourseItem,
        form: PingjiaoFormDetail,
        isFinalSubmit: Boolean
    ): String {
        val cleanBase = baseUrl.trimEnd('/')
        val endpoint = if (isFinalSubmit) {
            "$cleanBase/xspjgl/xspj_tjXspj.html?gnmkdm=$GNMKDM"
        } else {
            "$cleanBase/xspjgl/xspj_bcXspj.html?gnmkdm=$GNMKDM"
        }

        val payloadObj = JSONObject()
        payloadObj.put("courseId", item.id)
        payloadObj.put("isFinalSubmit", isFinalSubmit)

        val fieldsObj = JSONObject()
        form.hiddenFields.forEach { (k, v) -> fieldsObj.put(k, v) }
        fieldsObj.put("gnmkdm", GNMKDM)
        if (item.jxbId.isNotBlank()) fieldsObj.put("jxb_id", item.jxbId)
        if (item.kchId.isNotBlank()) fieldsObj.put("kch_id", item.kchId)
        if (item.jghId.isNotBlank()) fieldsObj.put("jgh_id", item.jghId)
        if (item.xsdm.isNotBlank()) fieldsObj.put("xsdm", item.xsdm)
        if (item.pjmbmcbId.isNotBlank()) fieldsObj.put("pjmbmcb_id", item.pjmbmcbId)
        if (item.sfcjlrjs.isNotBlank()) fieldsObj.put("sfcjlrjs", item.sfcjlrjs)
        fieldsObj.put("tjzt", if (isFinalSubmit) "1" else "0")
        fieldsObj.put(form.commentFieldName.ifBlank { "py" }, form.comment)

        val radiosArr = JSONArray()
        form.questions.forEach { q ->
            val sel = q.selectedOption
            if (sel != null) {
                fieldsObj.put(q.radioName, sel.value)
                radiosArr.put(
                    JSONObject()
                        .put("name", q.radioName)
                        .put("value", sel.value)
                        .put("pfdjdmxmbId", sel.pfdjdmxmbId)
                        .put("pfdjdmbId", sel.pfdjdmbId)
                )
            }
        }
        payloadObj.put("fields", fieldsObj)
        payloadObj.put("radios", radiosArr)

        return """
            (function() {
                try {
                    var req = $payloadObj;
                    var params = new URLSearchParams();
                    var keys = Object.keys(req.fields || {});
                    for (var i = 0; i < keys.length; i++) {
                        params.set(keys[i], String(req.fields[keys[i]] == null ? '' : req.fields[keys[i]]));
                    }
                    params.set('gnmkdm', '$GNMKDM');

                    fetch(${JSONObject.quote(endpoint)}, {
                        method: 'POST',
                        credentials: 'include',
                        headers: {
                            'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8',
                            'X-Requested-With': 'XMLHttpRequest'
                        },
                        body: params.toString()
                    }).then(function(r) {
                        return r.text().then(function(t) { return { status: r.status, text: t }; });
                    }).then(function(res) {
                        var raw = (res.text || '').replace(/^"+|"+$/g, '').trim();
                        var ok = res.status >= 200 && res.status < 300 &&
                            res.status !== 911 &&
                            (raw.indexOf('成功') >= 0 || raw === '1' || raw.toLowerCase() === 'true' || raw.indexOf('完成') >= 0);
                        var msg = raw || (ok ? (req.isFinalSubmit ? '提交成功' : '保存成功') : ('HTTP ' + res.status));
                        window.EcutAndroidBridge.onPingjiaoActionJson(JSON.stringify({
                            courseId: req.courseId,
                            isFinalSubmit: req.isFinalSubmit,
                            success: ok,
                            message: msg
                        }));
                    }).catch(function(err) {
                        window.EcutAndroidBridge.onPingjiaoActionJson(JSON.stringify({
                            courseId: req.courseId,
                            isFinalSubmit: req.isFinalSubmit,
                            success: false,
                            message: '网络请求失败: ' + (err && err.message ? err.message : String(err))
                        }));
                    });
                } catch (e) {
                    window.EcutAndroidBridge.onPingjiaoActionJson(JSON.stringify({
                        courseId: ${JSONObject.quote(item.id)},
                        isFinalSubmit: $isFinalSubmit,
                        success: false,
                        message: '提交异常: ' + e.message
                    }));
                }
            })();
        """.trimIndent()
    }
}
