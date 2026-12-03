// 골드스타몰 공통 자바스크립트
// 모든 화면 꼬리말(fragments/layout :: footer)에서 불러온다
// HTML 에는 data-* 속성만 적어 두고, 실제 동작은 이 파일이 맡는다
// (예전에는 onclick="...", onsubmit="..." 처럼 HTML 안에 직접 적었던 코드)

// 1) 확인 창 : data-confirm="문구" 가 붙은 폼은 제출하기 전에 확인 창을 띄운다
//    "취소"를 누르면 제출하지 않는다 (회원/상품/주문 삭제, 회원 탈퇴)
document.querySelectorAll('form[data-confirm]').forEach(function (form) {
    form.addEventListener('submit', function (event) {
        if (!confirm(form.dataset.confirm)) {
            event.preventDefault();
        }
    });
});

// 1-1) 로그인 확인 창 : data-login-confirm="로그인 화면 주소" 가 붙은 버튼은 (로그인하지 않은 손님에게만 붙는다)
//      누르면 "로그인 하시겠습니까?" 를 묻고, "확인"이면 로그인 화면으로, "취소"면 그대로 머문다
document.querySelectorAll('[data-login-confirm]').forEach(function (button) {
    button.addEventListener('click', function (event) {
        event.preventDefault();
        if (confirm('로그인 하시겠습니까?')) {
            location.href = button.dataset.loginConfirm;
        }
    });
});

// 2) 주소 채우기 : data-fill-target="입력칸 id" 가 붙은 라디오 버튼을 고르면
//    그 버튼의 값(주소)을 해당 입력칸에 채워 넣는다 (장바구니 주문서의 기본/추가 배송지 선택)
document.querySelectorAll('input[data-fill-target]').forEach(function (radio) {
    radio.addEventListener('change', function () {
        var target = document.getElementById(radio.dataset.fillTarget);
        if (target) {
            target.value = radio.value;
        }
    });
});

// 3) 이미지 숨기기 : data-remove-on-error 가 붙은 이미지는 파일이 없으면 지운다
//    (상품 사진이 없는 상품은 깨진 그림 대신 빈칸으로 보이게)
//    이 스크립트가 실행되기 전에 이미 불러오기에 실패한 이미지도 있으므로 두 경우를 모두 처리한다
document.querySelectorAll('img[data-remove-on-error]').forEach(function (img) {
    if (img.complete && img.naturalWidth === 0) {
        // 이미 실패한 이미지
        img.remove();
    } else {
        // 아직 불러오는 중인 이미지
        img.addEventListener('error', function () {
            img.remove();
        });
    }
});

// 4) 전화번호 하이픈 자동 입력 : data-phone-format 이 붙은 입력칸은 숫자만 입력해도 "010-1234-5678" 처럼 바뀐다
//    서버의 MemberValidator.normalizePhone 과 같은 규칙
//    - 서울(02) : 앞자리 2자리. 02-123-4567(9자리), 02-1234-5678(10자리)
//    - 그 외    : 앞자리 3자리. 031-123-4567(10자리), 010-1234-5678(11자리)
//    입력을 편하게 해 주는 기능일 뿐이고, 진짜 형식 검사와 중복 검사는 서버에서 한다
function formatPhone(value) {
    var digits = value.replace(/[^0-9]/g, '');
    var seoul = digits.indexOf('02') === 0;
    var p = seoul ? 2 : 3;                  // 앞자리 길이
    var max = seoul ? 10 : 11;              // 최대 자리 수
    digits = digits.substring(0, max);

    if (digits.length <= p) {
        return digits;                                                         // 02, 010
    }
    if (digits.length <= p + 3) {
        return digits.substring(0, p) + '-' + digits.substring(p);             // 02-123, 010-123
    }
    if (digits.length < max) {
        // 가운데 3자리 : 02-123-4567, 031-123-4567 (입력 중인 010-123-4 도 여기)
        return digits.substring(0, p) + '-' + digits.substring(p, p + 3) + '-' + digits.substring(p + 3);
    }
    // 가운데 4자리 : 02-1234-5678, 010-1234-5678
    return digits.substring(0, p) + '-' + digits.substring(p, p + 4) + '-' + digits.substring(p + 4);
}

document.querySelectorAll('input[data-phone-format]').forEach(function (input) {
    // 이미 들어 있는 값(회원 정보에서 채운 번호 등)도 형식을 맞춰 둔다
    input.value = formatPhone(input.value);

    input.addEventListener('input', function () {
        // 가운데를 고칠 때 커서가 맨 끝으로 튀지 않도록,
        // 커서 앞에 숫자가 몇 개 있었는지 기억했다가 바뀐 값에서 같은 자리로 커서를 옮긴다
        var digitsBeforeCursor = input.value.substring(0, input.selectionStart).replace(/[^0-9]/g, '').length;
        var formatted = formatPhone(input.value);
        input.value = formatted;

        var cursor = 0;
        var count = 0;
        while (cursor < formatted.length && count < digitsBeforeCursor) {
            if (/[0-9]/.test(formatted[cursor])) {
                count++;
            }
            cursor++;
        }
        input.setSelectionRange(cursor, cursor);
    });
});

// 5) 중복 확인 버튼 : data-check-url 이 붙은 버튼을 누르면 새로고침 없이 서버에 물어보고 결과를 보여 준다
//    data-check-url      : 물어볼 주소 (예: /members/check-login-id)
//    data-check-input    : 검사할 입력칸 id   (그 값을 ?loginId=... 처럼 입력칸 name 으로 보낸다)
//    data-check-result   : 결과 문구를 넣을 칸 id
//    data-check-required : 이 속성이 있으면 "사용 가능" 확인을 받기 전에는 폼을 제출할 수 없다
//    서버는 {"available": true/false, "message": "..."} 형태의 JSON 을 돌려준다
//    (막는 것은 편의 기능일 뿐이고, 가입할 때 서버가 아이디 중복을 한 번 더 검사한다)
document.querySelectorAll('button[data-check-url]').forEach(function (button) {
    var input = document.getElementById(button.dataset.checkInput);
    var result = document.getElementById(button.dataset.checkResult);
    var checkedValue = null;   // "사용 가능" 확인을 받은 값 (확인 전이거나 사용 불가면 null)

    function showResult(text, ok) {
        result.textContent = text;
        result.className = 'check-message ' + (ok ? 'ok' : 'fail');
    }

    button.addEventListener('click', function () {
        var value = input.value.trim();
        var url = button.dataset.checkUrl + '?' + encodeURIComponent(input.name) + '=' + encodeURIComponent(value);
        checkedValue = null;
        // fetch : 페이지를 그대로 둔 채 서버와 데이터만 주고받는다 (AJAX)
        fetch(url)
            .then(function (response) { return response.json(); })
            .then(function (data) {
                // 응답을 기다리는 동안 아이디를 바꿨다면 이 결과는 버린다
                if (input.value.trim() !== value) {
                    return;
                }
                showResult(data.message, data.available);
                if (data.available) {
                    checkedValue = value;
                }
            })
            .catch(function () { showResult('확인하지 못했습니다. 잠시 후 다시 시도해 주세요.', false); });
    });

    // 확인한 뒤에 아이디를 바꾸면 예전 결과는 지운다 (다시 확인해야 한다)
    input.addEventListener('input', function () {
        checkedValue = null;
        result.textContent = '';
        result.className = 'check-message';
    });

    // 중복 확인을 하지 않았으면 제출을 막는다
    if (button.hasAttribute('data-check-required') && input.form) {
        input.form.addEventListener('submit', function (event) {
            if (checkedValue === null || checkedValue !== input.value.trim()) {
                event.preventDefault();
                showResult('아이디 중복 확인을 해 주세요.', false);
                input.focus();
            }
        });
    }
});

// 6) 상품 상세 탭 메뉴 : data-tab-nav 안의 링크(#영역id) 중, 지금 화면에 보이는 영역의 탭에 active 를 붙인다
//    탭을 누르면 그 영역으로 이동하고(링크 기본 동작), 스크롤하면 보고 있는 영역의 탭에 색이 칠해진다
document.querySelectorAll('[data-tab-nav]').forEach(function (nav) {
    var links = Array.prototype.slice.call(nav.querySelectorAll('a[href^="#"]'));

    function update() {
        // 탭 메뉴 바로 아래 지점을 지나간 영역 중 마지막 영역을 "지금 보는 영역"으로 본다
        var line = nav.getBoundingClientRect().bottom + 10;
        var current = links[0];
        links.forEach(function (link) {
            var section = document.getElementById(link.getAttribute('href').substring(1));
            if (section && section.getBoundingClientRect().top <= line) {
                current = link;
            }
        });
        links.forEach(function (link) {
            link.classList.toggle('active', link === current);
        });
    }

    window.addEventListener('scroll', update, { passive: true });
    update();
});

// 결제 수단 종류에 맞는 카드사 / 은행만 고르게 하기 : data-payment-type="카드사/은행 선택 상자 id" 가 붙은 종류 선택 상자
//    카드(신용카드 / 체크카드 / 하이브리드카드)를 고르면 은행 목록을, 계좌를 고르면 카드사 목록을 막는다 (마이페이지 결제 수단 등록)
//    잘못 고르는 것을 막아 줄 뿐이고, 진짜 검사는 서버(PaymentMethodService)에서 한다
document.querySelectorAll('select[data-payment-type]').forEach(function (typeSelect) {
    var companySelect = document.getElementById(typeSelect.dataset.paymentType);
    if (!companySelect) {
        return;
    }

    function updateCompanies() {
        var card = typeSelect.options[typeSelect.selectedIndex].dataset.card;
        companySelect.querySelectorAll('optgroup').forEach(function (group) {
            group.disabled = group.dataset.card !== card;
        });
        // 이미 고른 카드사 / 은행이 막힌 목록에 있으면 선택을 지운다
        var selected = companySelect.options[companySelect.selectedIndex];
        if (selected && selected.parentElement.disabled) {
            companySelect.value = '';
        }
        updateNumberFormat();

        // 종류에 따라 바뀌는 칸 : data-show-types="종류 종류 ..." 에 고른 종류가 있을 때만 보인다
        //   (CVC / 카드 비밀번호는 카드만, 한도는 신용카드만, 잔액은 체크카드 / 하이브리드카드 / 계좌만)
        //   숨긴 칸은 막아서(disabled) 보내지 않고 필수 검사도 하지 않는다
        var type = typeSelect.value;
        typeSelect.form.querySelectorAll('[data-show-types]').forEach(function (box) {
            var show = box.dataset.showTypes.split(' ').indexOf(type) !== -1;
            box.hidden = !show;
            box.querySelectorAll('input').forEach(function (input) {
                input.disabled = !show;
            });
        });
    }

    // 번호 칸의 자리 나누기와 입력 예시 : 카드면 4-4-4-4, 계좌면 고른 은행의 형식(은행 option 의 data-format)
    //   은행을 아직 고르지 않았으면 자리 나누기를 끄고 계좌 예시(data-placeholder-account)를 보여 준다
    function updateNumberFormat() {
        var card = typeSelect.options[typeSelect.selectedIndex].dataset.card === 'true';
        var bank = companySelect.options[companySelect.selectedIndex];
        var format = '';
        if (card) {
            format = '4-4-4-4';
        } else if (bank && bank.dataset.format) {
            format = bank.dataset.format;
        }

        typeSelect.form.querySelectorAll('input[data-number-format]').forEach(function (input) {
            input.dataset.groups = format;
            if (format) {
                input.placeholder = formatPlaceholder(format);
                if (input.value) {
                    input.value = formatGroupedNumber(input.value, format, false);
                }
            } else {
                input.placeholder = input.dataset.placeholderAccount;
            }
        });
    }

    typeSelect.addEventListener('change', updateCompanies);
    companySelect.addEventListener('change', updateNumberFormat);
    updateCompanies();
});

// 카드번호 / 계좌번호 하이픈 자동 입력 : data-number-format 이 붙은 칸은 정해진 자리마다 하이픈(-)이 들어간다
//    자리 나누기는 위의 결제 수단 선택 상자가 data-groups 로 알려 준다 (예: "4-4-4-4", "6-2-6")
//    예) 카드 4444 → 4444-, 16자리 → 4444-5555-6666-7777 / KB국민은행(6-2-6) 123456 → 123456-, 14자리 → 123456-12-123456
//    data-groups 가 비어 있으면(계좌인데 은행을 아직 고르지 않음) 하이픈을 넣지 않는다
//    입력을 편하게 해 주는 기능일 뿐이고, 진짜 검사는 서버(PaymentMethodService)에서 한다 (하이픈이 없어도 된다)
function formatGroupedNumber(value, format, addTrailingHyphen) {
    var sizes = format.split('-').map(Number);
    var total = sizes.reduce(function (sum, size) { return sum + size; }, 0);
    var digits = value.replace(/[^0-9]/g, '').substring(0, total);

    var parts = [];
    var start = 0;
    var filledAll = true;   // 지금까지의 칸을 모두 꽉 채웠는지
    for (var i = 0; i < sizes.length && start < digits.length; i++) {
        var part = digits.substring(start, start + sizes[i]);
        parts.push(part);
        filledAll = part.length === sizes[i];
        start = start + sizes[i];
    }
    var formatted = parts.join('-');
    // 한 칸을 다 채웠으면 다음 칸으로 넘어가도록 뒤에 하이픈을 미리 붙인다 (마지막 칸까지 다 채웠으면 붙이지 않는다)
    if (addTrailingHyphen && digits.length > 0 && filledAll && digits.length < total) {
        formatted = formatted + '-';
    }
    return formatted;
}

// 입력 예시 : "6-2-6" → "000000-00-000000"
function formatPlaceholder(format) {
    return format.split('-').map(function (size) { return '0'.repeat(Number(size)); }).join('-');
}

document.querySelectorAll('input[data-number-format]').forEach(function (input) {
    input.addEventListener('input', function (event) {
        var format = input.dataset.groups;
        if (!format) {
            return;
        }
        var atEnd = input.selectionStart === input.value.length;
        // 지우는 중에는 뒤에 하이픈을 다시 붙이지 않는다 (붙이면 하이픈을 지울 수가 없다)
        var deleting = event.inputType && event.inputType.indexOf('delete') === 0;
        var digitsBeforeCursor = input.value.substring(0, input.selectionStart).replace(/[^0-9]/g, '').length;

        var formatted = formatGroupedNumber(input.value, format, atEnd && !deleting);
        input.value = formatted;

        // 커서 자리 : 맨 끝에서 입력 중이면 맨 끝, 가운데를 고치는 중이면 같은 숫자 뒤 (전화번호 칸과 같은 방법)
        var cursor = formatted.length;
        if (!atEnd) {
            cursor = 0;
            var count = 0;
            while (cursor < formatted.length && count < digitsBeforeCursor) {
                if (/[0-9]/.test(formatted[cursor])) {
                    count++;
                }
                cursor++;
            }
        }
        input.setSelectionRange(cursor, cursor);
    });
});
