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
