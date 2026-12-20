// 保持无脚本时仍可使用普通密码框。
document.querySelectorAll('button[data-reveal]').forEach(button => {
    const input = document.getElementById(button.getAttribute('aria-controls'));
    if (!input) return;
    button.hidden = false;
    button.addEventListener('click', () => {
        const reveal = input.type === 'password';
        input.type = reveal ? 'text' : 'password';
        button.setAttribute('aria-pressed', String(reveal));
        const use = button.querySelector('use');
        use.setAttribute('href', use.getAttribute('href').split('#')[0] + (reveal ? '#eye' : '#show'));
    });
});

// 群发的复选框在表单外，通过 form="compose" 关联。只处理本页属于该表单的选项。
document.querySelectorAll('button[data-select-all]').forEach(button => {
    const items = Array.from(button.form.elements).filter(
        input => input.type === 'checkbox' && input.name === 'ids' && !input.disabled
    );
    if (!items.length) return;

    const group = button.closest('.page-selection');
    const status = group.querySelector('[role="status"]');
    function updateSelection() {
        const count = items.filter(input => input.checked).length;
        button.textContent = count === items.length ? '取消全选' : '全选本页';
        status.textContent = '已选 ' + count + ' / ' + items.length;
    }

    button.addEventListener('click', () => {
        const select = !items.every(input => input.checked);
        items.forEach(input => { input.checked = select; });
        updateSelection();
    });
    items.forEach(input => input.addEventListener('change', updateSelection));
    window.addEventListener('pageshow', updateSelection);
    updateSelection();
    group.hidden = false;
});
