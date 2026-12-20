// 预览仅在浏览器内完成，保存时由服务端重新校验和编码。
(() => {
    const file = document.querySelector('#cover');
    const preview = document.querySelector('#cover-preview');
    const remove = document.querySelector('#remove-cover');
    const cancel = document.querySelector('#cover-cancel');
    const state = document.querySelector('#cover-state');
    const original = preview.getAttribute('src');
    let localUrl;

    function showImage(src, alt) {
        preview.hidden = !src;
        preview.alt = alt;
        if (src) preview.src = src;
        else preview.removeAttribute('src');
    }

    function reset() {
        if (localUrl) URL.revokeObjectURL(localUrl);
        localUrl = null;
        cancel.hidden = true;
        file.setCustomValidity('');
        state.textContent = remove?.checked ? '保存后将移除原封面。' : '';
        showImage(remove?.checked ? null : original, '当前封面');
    }

    function reject(message) {
        reset();
        cancel.hidden = false;
        state.textContent = message;
        file.setCustomValidity(message);
    }

    file.addEventListener('change', () => {
        const image = file.files[0];
        if (remove) remove.checked = false;
        reset();
        if (!image) return;
        if (!image.size || image.size > 2 * 1024 * 1024) {
            reject('请选择非空且不超过 2 MB 的图片。');
            return;
        }
        if (image.type && !['image/jpeg', 'image/png'].includes(image.type)) {
            reject('请选择 JPG 或 PNG 图片。');
            return;
        }
        const url = URL.createObjectURL(image);
        localUrl = url;
        const probe = new Image();
        probe.onload = () => {
            if (url !== localUrl) return;
            const {naturalWidth: w, naturalHeight: h} = probe;
            if (w > 6000 || h > 6000 || w * h > 12000000) {
                reject('每边最多 6000 像素，总像素不能超过 1200 万。');
                return;
            }
            state.textContent = image.name + ' · ' + w + ' × ' + h;
            showImage(url, '待保存的封面');
        };
        probe.onerror = () => {
            if (url === localUrl) reject('无法读取图片，请重新选择。');
        };
        cancel.hidden = false;
        probe.src = url;
    });

    function clearSelection() {
        file.value = '';
        reset();
    }
    remove?.addEventListener('change', clearSelection);
    cancel.addEventListener('click', () => {
        clearSelection();
        file.focus();
    });
})();

// 保存前显示数量变化，服务端会在持有图书行锁时重新核算。
const onsiteInput = document.querySelector('input[name="onsiteCopies"]');
if (onsiteInput) {
    const summary = document.getElementById('stock-summary');
    const borrowed = Number(onsiteInput.dataset.borrowed);
    const held = Number(onsiteInput.dataset.held);
    const preview = () => {
        const n = onsiteInput.valueAsNumber;
        summary.textContent = onsiteInput.validity.valid
            ? `总册数为 ${n + borrowed} 册，可借 ${n - held} 册。`
            : '请填写范围内的整数。';
    };
    onsiteInput.addEventListener('input', preview);
    preview();
}
