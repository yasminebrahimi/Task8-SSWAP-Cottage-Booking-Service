'use strict';

(() => {
    const form = document.getElementById('search-form');
    const searchButton = document.getElementById('search-button');
    const buttonLabel = searchButton.querySelector('.button-label');
    const statusMessage = document.getElementById('status-message');
    const resultsSection = document.getElementById('results-section');
    const resultCount = document.getElementById('result-count');
    const resultSummary = document.getElementById('result-summary');
    const suggestionsList = document.getElementById('suggestions-list');

    function setStatus(message, isError = false) {
        statusMessage.textContent = message;
        statusMessage.classList.toggle('error', isError);
        statusMessage.hidden = !message;
        statusMessage.setAttribute('role', isError ? 'alert' : 'status');
    }

    function appendDetail(container, label, value) {
        const item = document.createElement('div');
        item.className = 'detail-item';
        const labelNode = document.createElement('span');
        labelNode.textContent = label;
        const valueNode = document.createElement('strong');
        valueNode.textContent = value;
        item.append(labelNode, valueNode);
        container.append(item);
    }

    function safeHttpUrl(value) {
        if (typeof value !== 'string' || value.trim() === '') return null;
        try {
            const url = new URL(value);
            return url.protocol === 'http:' || url.protocol === 'https:' ? url.href : null;
        } catch (_error) {
            return null;
        }
    }

    function createSuggestionCard(suggestion) {
        const card = document.createElement('article');
        card.className = 'suggestion-card';

        const imageUrl = safeHttpUrl(suggestion.cottageImage);
        if (imageUrl) {
            const imageWrap = document.createElement('div');
            imageWrap.className = 'cottage-image-wrap';
            const image = document.createElement('img');
            image.className = 'cottage-image';
            image.src = imageUrl;
            image.alt = `Cottage at ${suggestion.cottageAddress || 'the suggested address'}`;
            image.loading = 'lazy';
            image.addEventListener('error', () => imageWrap.remove(), { once: true });
            imageWrap.append(image);
            card.append(imageWrap);
        }

        const content = document.createElement('div');
        content.className = 'suggestion-content';

        const topline = document.createElement('div');
        topline.className = 'suggestion-topline';
        const bookingNumber = document.createElement('span');
        bookingNumber.className = 'booking-number';
        bookingNumber.textContent = suggestion.bookingNumber || 'Booking suggestion';
        const booker = document.createElement('span');
        booker.className = 'booker-name';
        booker.textContent = suggestion.bookerName ? `For ${suggestion.bookerName}` : '';
        topline.append(bookingNumber, booker);

        const address = document.createElement('h3');
        address.textContent = suggestion.cottageAddress || 'Cottage address not provided';

        const period = document.createElement('p');
        period.className = 'booking-period';
        const periodLabel = document.createElement('span');
        periodLabel.textContent = 'Suggested booking period';
        const periodValue = document.createElement('strong');
        periodValue.textContent = `${suggestion.bookingStart || '—'} – ${suggestion.bookingEnd || '—'}`;
        period.append(periodLabel, periodValue);

        const details = document.createElement('div');
        details.className = 'details-grid';
        appendDetail(details, 'Capacity', `${suggestion.actualCapacity} people`);
        appendDetail(details, 'Bedrooms', String(suggestion.actualBedrooms));
        appendDetail(details, 'Distance from lake', `${suggestion.actualDistanceFromLake} m`);
        appendDetail(details, 'Nearest city', suggestion.nearestCityName || '—');
        appendDetail(details, 'Distance to city', `${suggestion.actualDistanceToCity} km`);

        content.append(topline, address, period, details);

        const cottageUrl = safeHttpUrl(suggestion.suggestedCottage);
        if (cottageUrl) {
            const link = document.createElement('a');
            link.className = 'cottage-link';
            link.href = cottageUrl;
            link.target = '_blank';
            link.rel = 'noopener noreferrer';
            link.textContent = 'Open cottage resource ↗';
            content.append(link);
        }

        card.append(content);
        return card;
    }

    function renderSuggestions(data) {
        suggestionsList.replaceChildren();
        const suggestions = Array.isArray(data.suggestions) ? data.suggestions : [];
        resultCount.textContent = `${suggestions.length} ${suggestions.length === 1 ? 'match' : 'matches'}`;
        resultSummary.textContent = `Response received from ${data.serviceUrl || 'the remote SSWAP service'}.`;

        if (suggestions.length === 0) {
            const empty = document.createElement('div');
            empty.className = 'empty-results';
            empty.textContent = 'No cottages matched these requirements. Try adjusting the capacity, distances, dates, or start-date shift.';
            suggestionsList.append(empty);
        } else {
            const fragment = document.createDocumentFragment();
            suggestions.forEach((suggestion) => fragment.append(createSuggestionCard(suggestion)));
            suggestionsList.append(fragment);
        }
        resultsSection.hidden = false;
    }

    // ------------------------------------------------------------------
    // Task 8: service presets
    // ------------------------------------------------------------------
    const serviceUrlInput = document.getElementById('serviceUrl');
    const ontologyUrlsInput = document.getElementById('ontologyUrls');
    const base = `${window.location.protocol}//${window.location.host}`;
    const PRESETS = {
        own: {
            serviceUrl: `${base}/cottage-booking-sswap/CottageBookingService`,
            ontologyUrls: ''
        },
        g06: {
            serviceUrl: `${base}/fake-cottage-service/group06/CottageBookingService`,
            ontologyUrls: [
                `${base}/fake-cottage-service/onto/group06/cottageServiceOntology.owl`,
                `${base}/fake-cottage-service/onto/group06/cottageOntology.owl`
            ].join('\n')
        },
        g05: {
            serviceUrl: `${base}/fake-cottage-service/group05/CottageBookingService`,
            ontologyUrls: [
                `${base}/fake-cottage-service/onto/group05/cottage-service.ttl`,
                `${base}/fake-cottage-service/onto/group05/cottage.owl`
            ].join('\n')
        }
    };
    document.querySelectorAll('[data-preset]').forEach((button) => {
        button.addEventListener('click', () => {
            const preset = PRESETS[button.dataset.preset];
            serviceUrlInput.value = preset.serviceUrl;
            ontologyUrlsInput.value = preset.ontologyUrls;
            setStatus(`Service set to ${preset.serviceUrl}`);
        });
    });

    // ------------------------------------------------------------------
    // Task 8: alignment dialog
    // ------------------------------------------------------------------
    const dialog = document.getElementById('alignment-dialog');
    const alignmentForm = document.getElementById('alignment-form');
    const alignmentRows = document.getElementById('alignment-rows');
    const alignmentStage = document.getElementById('alignment-stage');
    const alignmentTitle = document.getElementById('alignment-title');
    const alignmentIntro = document.getElementById('alignment-intro');
    const alignmentMeta = document.getElementById('alignment-meta');
    const alignmentCount = document.getElementById('alignment-count');
    const alignmentWarning = document.getElementById('alignment-warning');
    const thresholdInput = document.getElementById('alignment-threshold');
    const alignmentSummary = document.getElementById('alignment-summary');
    let currentProposal = null;
    let dialogResolve = null;

    function scoreClass(score, threshold) {
        if (score >= threshold) return 'ok';
        if (score >= threshold - 0.2) return 'mid';
        return 'low';
    }

    function addMeta(term, value) {
        const dt = document.createElement('dt');
        dt.textContent = term;
        const dd = document.createElement('dd');
        dd.textContent = value;
        alignmentMeta.append(dt, dd);
    }

    function updateRowStates() {
        if (!currentProposal) return;
        const threshold = Number(thresholdInput.value) || 0;
        let unmappedLow = 0;
        alignmentRows.querySelectorAll('tr').forEach((tr) => {
            const select = tr.querySelector('select');
            const row = currentProposal.rows[Number(tr.dataset.index)];
            const key = select.value;
            const score = key ? (row.optionScores[key] ?? 0) : 0;
            const badge = tr.querySelector('.badge');
            badge.textContent = key ? score.toFixed(2) : '—';
            badge.className = `badge ${key ? scoreClass(score, threshold) : 'low'}`;
            const status = tr.querySelector('.row-status');
            const isAuto = key && key === row.proposed && row.score >= threshold;
            const changed = key !== (tr.dataset.initial || '');
            tr.classList.toggle('needs-review', !key && row.score < threshold);
            if (!key) {
                status.textContent = row.proposed ? '⚠ choose manually' : 'no correspondence';
                if (row.proposed) unmappedLow += 1;
            } else if (isAuto && !changed) {
                status.textContent = '✓ automatic';
            } else {
                status.textContent = '✎ manual';
            }
        });
        alignmentWarning.hidden = unmappedLow === 0;
        alignmentWarning.textContent = unmappedLow
            ? `${unmappedLow} term(s) below the threshold have no correspondence yet. Choose a remote term, or leave them empty if the remote service has no equivalent.`
            : '';
    }

    function openAlignmentDialog(proposal) {
        currentProposal = proposal;
        const threshold = proposal.threshold ?? 0.7;
        thresholdInput.value = threshold.toFixed(2);
        const isInput = proposal.stage === 'input';
        alignmentStage.textContent = isInput ? 'Step 1 of 2 · Request (RIG) alignment' : 'Step 2 of 2 · Response (RRG) alignment';
        alignmentTitle.textContent = isInput
            ? 'Map our request terms to the remote service'
            : 'Map the remote response to our suggestion terms';
        alignmentIntro.textContent = isInput
            ? 'The remote service uses a different ontology. The alignment module compared our booking.owl request properties with the properties found in the remote RDG and ontology. Confirm or correct the proposed correspondences.'
            : 'The remote RRG has been received. Confirm how its terms (and property paths) correspond to the fields of our booking suggestions.';

        alignmentMeta.replaceChildren();
        addMeta('Remote service', proposal.serviceUrl);
        (proposal.classes || []).forEach((c) => {
            if (c.remote) addMeta(`Class ${c.local}`, `≈ ${c.remoteDisplay} (${Number(c.score).toFixed(2)})`);
        });
        if (!isInput) addMeta('Suggestions reached via', proposal.anchorDisplay);
        addMeta('Ontology sources', (proposal.ontologySources || []).length
            ? proposal.ontologySources.join(', ')
            : 'RDG/RRG only');

        const candidates = new Map((proposal.candidates || []).map((c) => [c.key, c]));
        alignmentRows.replaceChildren();
        proposal.rows.forEach((row, index) => {
            const tr = document.createElement('tr');
            tr.dataset.index = String(index);

            const localCell = document.createElement('td');
            const strong = document.createElement('strong');
            strong.textContent = row.localLabel;
            const code = document.createElement('code');
            code.textContent = row.local;
            localCell.append(strong, document.createElement('br'), code);

            const selectCell = document.createElement('td');
            const select = document.createElement('select');
            select.setAttribute('aria-label', `Remote term for ${row.local}`);
            const none = document.createElement('option');
            none.value = '';
            none.textContent = '(no correspondence)';
            select.append(none);
            Object.entries(row.optionScores)
                .sort((a, b) => b[1] - a[1])
                .forEach(([key, score]) => {
                    const candidate = candidates.get(key);
                    if (!candidate) return;
                    const option = document.createElement('option');
                    option.value = key;
                    const star = key === row.proposed ? '★ ' : '';
                    const onlyOntology = candidate.inData === false ? ' · ontology only' : '';
                    option.textContent = `${star}${candidate.display}  (${Number(score).toFixed(2)}${onlyOntology})`;
                    select.append(option);
                });
            // above threshold: preselect the proposal; below: the user has to choose
            const initial = row.proposed && row.score >= threshold ? row.proposed : '';
            select.value = initial;
            tr.dataset.initial = initial;
            if (!initial && row.proposed) {
                const hint = document.createElement('small');
                hint.className = 'best-guess';
                const candidate = candidates.get(row.proposed);
                hint.textContent = `Best guess: ${candidate ? candidate.display : row.proposed} (${Number(row.score).toFixed(2)})`;
                selectCell.append(select, hint);
            } else {
                selectCell.append(select);
            }
            select.addEventListener('change', updateRowStates);

            const scoreCell = document.createElement('td');
            const badge = document.createElement('span');
            badge.className = 'badge';
            scoreCell.append(badge);
            if (row.proposed) {
                scoreCell.title = `name ${row.scoreName} · tokens ${row.scoreToken} · datatype ${row.scoreType}`;
            }

            const statusCell = document.createElement('td');
            statusCell.className = 'row-status';

            tr.append(localCell, selectCell, scoreCell, statusCell);
            alignmentRows.append(tr);
        });
        const autoCount = proposal.rows.filter((r) => r.proposed && r.score >= threshold).length;
        alignmentCount.textContent = `${autoCount}/${proposal.rows.length} automatic`;
        updateRowStates();
        dialog.showModal();
        return new Promise((resolve) => { dialogResolve = resolve; });
    }

    thresholdInput.addEventListener('input', updateRowStates);

    document.getElementById('alignment-cancel').addEventListener('click', () => {
        dialog.close();
        if (dialogResolve) dialogResolve(false);
        dialogResolve = null;
    });

    alignmentForm.addEventListener('submit', async (event) => {
        event.preventDefault();
        const proposal = currentProposal;
        const candidates = new Map((proposal.candidates || []).map((c) => [c.key, c]));
        const threshold = Number(thresholdInput.value) || 0;
        const mappings = [];
        alignmentRows.querySelectorAll('tr').forEach((tr) => {
            const row = proposal.rows[Number(tr.dataset.index)];
            const key = tr.querySelector('select').value;
            const candidate = key ? candidates.get(key) : null;
            mappings.push({
                local: row.local,
                remotePath: candidate ? candidate.path : [],
                remoteDatatype: candidate ? candidate.datatype : null,
                remoteKind: candidate ? candidate.kind : null,
                display: candidate ? candidate.display : null,
                score: key ? (row.optionScores[key] ?? 0) : 0,
                automatic: Boolean(key && key === row.proposed && row.score >= threshold
                    && key === (tr.dataset.initial || ''))
            });
        });
        const payload = {
            serviceUrl: proposal.serviceUrl,
            stage: proposal.stage,
            threshold,
            anchor: proposal.anchor || '',
            classes: proposal.classes || [],
            ontologySources: proposal.ontologySources || [],
            mappings
        };
        try {
            const response = await fetch('api/alignment', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json;charset=UTF-8' },
                body: JSON.stringify(payload)
            });
            const data = await response.json();
            if (!response.ok || data.success !== true) {
                throw new Error(data.error || `Saving failed (HTTP ${response.status})`);
            }
            dialog.close();
            setStatus(`Alignment saved to ${data.file} and ${data.rdfFile}. Continuing the search…`);
            if (dialogResolve) dialogResolve(true);
            dialogResolve = null;
        } catch (error) {
            alignmentWarning.hidden = false;
            alignmentWarning.textContent = error instanceof Error ? error.message : 'Saving failed.';
        }
    });

    document.getElementById('reset-alignment-button').addEventListener('click', async () => {
        const url = serviceUrlInput.value.trim();
        if (!url) return;
        try {
            const response = await fetch(`api/alignment?serviceUrl=${encodeURIComponent(url)}`, { method: 'DELETE' });
            const data = await response.json();
            setStatus(data.deleted
                ? 'Saved alignment removed. The next search will build a new alignment.'
                : 'No saved alignment for this service yet.');
        } catch (_error) {
            setStatus('Could not reset the alignment.', true);
        }
    });

    // ------------------------------------------------------------------
    // Search (with alignment steps)
    // ------------------------------------------------------------------
    async function callSearch() {
        const response = await fetch(form.action, {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
            body: new URLSearchParams(new FormData(form)),
            credentials: 'same-origin'
        });
        const responseText = await response.text();
        let data;
        try {
            data = JSON.parse(responseText);
        } catch (_error) {
            throw new Error(`The Mediator returned an unexpected response (HTTP ${response.status}).`);
        }
        if (data.needsAlignment) return data;
        if (!response.ok || data.success !== true) {
            throw new Error(data.error || `The search failed (HTTP ${response.status}).`);
        }
        return data;
    }

    form.addEventListener('submit', async (event) => {
        event.preventDefault();
        if (!form.reportValidity()) return;

        setStatus('Contacting the SSWAP service… The Mediator is retrieving the RDG, submitting the RIG, and waiting for the RRG.');
        resultsSection.hidden = true;
        alignmentSummary.hidden = true;
        suggestionsList.replaceChildren();
        searchButton.disabled = true;
        buttonLabel.textContent = 'Searching…';

        try {
            let data = await callSearch();
            // at most two alignment steps (request, then response)
            for (let step = 0; step < 3 && data.needsAlignment; step += 1) {
                setStatus(data.proposal.stage === 'input'
                    ? 'New remote ontology detected. Please confirm the request alignment.'
                    : 'Response received. Please confirm the response alignment.');
                const confirmed = await openAlignmentDialog(data.proposal);
                if (!confirmed) {
                    setStatus('Search cancelled: the alignment was not confirmed.', true);
                    return;
                }
                data = await callSearch();
            }
            if (data.needsAlignment) {
                throw new Error('The alignment could not be completed.');
            }

            renderSuggestions(data);
            if (data.alignmentFile) {
                alignmentSummary.replaceChildren();
                alignmentSummary.append(`Ontology alignment used: ${data.alignmentFile} · `);
                const link = document.createElement('a');
                link.href = `api/alignment?serviceUrl=${encodeURIComponent(data.serviceUrl)}`;
                link.target = '_blank';
                link.rel = 'noopener';
                link.textContent = 'view alignment';
                alignmentSummary.append(link);
                alignmentSummary.hidden = false;
            }
            setStatus(`Search completed. The Mediator received ${data.count} suggestion${data.count === 1 ? '' : 's'}.`);
            resultsSection.scrollIntoView({ behavior: 'smooth', block: 'start' });
        } catch (error) {
            setStatus(error instanceof Error ? error.message : 'The search could not be completed.', true);
        } finally {
            searchButton.disabled = false;
            buttonLabel.textContent = 'Search cottages';
        }
    });

    form.addEventListener('reset', () => {
        setStatus('');
        resultsSection.hidden = true;
        suggestionsList.replaceChildren();
    });
})();
