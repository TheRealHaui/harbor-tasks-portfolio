// Time page helpers: filter task options by project, live timer display.
(function () {
    'use strict';

    function bindProjectTask(container) {
        const project = container.querySelector('.project-select');
        const task = container.querySelector('.task-select');
        if (!project || !task) return;
        const all = Array.from(task.options).filter(o => o.value !== '');
        function refresh() {
            const pid = project.value;
            let selectedStillValid = false;
            all.forEach(o => {
                const visible = o.dataset.project === pid;
                o.hidden = !visible;
                o.disabled = !visible;
                if (visible && o.selected) selectedStillValid = true;
            });
            if (!selectedStillValid) task.value = '';
            task.disabled = !all.some(o => o.dataset.project === pid);
        }
        project.addEventListener('change', refresh);
        refresh();
    }

    document.querySelectorAll('form').forEach(bindProjectTask);

    const elapsed = document.querySelector('.elapsed[data-start]');
    if (elapsed) {
        // server sends local date time without zone, parse as local
        const start = new Date(elapsed.dataset.start);
        function tick() {
            let s = Math.max(0, Math.floor((Date.now() - start.getTime()) / 1000));
            const h = Math.floor(s / 3600);
            s -= h * 3600;
            const m = Math.floor(s / 60);
            s -= m * 60;
            elapsed.textContent = h + ':' + String(m).padStart(2, '0') + ':' + String(s).padStart(2, '0');
        }
        tick();
        setInterval(tick, 1000);
    }
})();
