// The server sends a full snapshot on join, then incremental object and set changes.
var objectMerger = (function () {
    var removed = "##REMOVED##";
    function same(a, b) {
        return a === b || (a && b && a.id !== undefined && a.id === b.id);
    }
    function merge(source, target) {
        if (!target || typeof target !== "object") throw new TypeError("Expected an object");
        Object.keys(source).forEach(function (name) {
            var value = source[name];
            var key = name.split(removed)[0];
            if (value === removed) {
                delete target[key];
            } else if (Array.isArray(value)) {
                var list = target[key] || [];
                value.forEach(function (entry) {
                    var found = list.some(function (item) { return same(item, entry); });
                    if (name !== key) {
                        list = list.filter(function (item) { return !same(item, entry); });
                    } else if (!found) {
                        list.push(entry);
                    }
                });
                target[key] = list;
            } else if (value !== null && typeof value === "object") {
                if (target[key] == null) target[key] = {};
                merge(value, target[key]);
            } else {
                target[key] = value;
            }
        });
    }
    return {merge: merge};
})();
if (typeof define === "function" && define.amd) define([], function () { return objectMerger; });
