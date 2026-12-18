window.createPasswordRequirement = function(input, hint, required) {
    let submitted = false;

    function update() {
        const passwordValue = input.value;
        const hasNumber = /\d/.test(passwordValue);
        const hasSpecialCharacter = /[^A-Za-z0-9\s]/.test(passwordValue);
        const hasMinimumLength = passwordValue.length >= 8;
        const passwordIsValid = passwordValue.length === 0
            ? !required
            : hasMinimumLength && hasNumber && hasSpecialCharacter;
        const showRequirements = required || passwordValue.length > 0;
        const lengthRule = hint.querySelector('[data-password-rule="length"]');

        input.setAttribute("aria-invalid", String(submitted && !passwordIsValid));
        if (lengthRule) {
            lengthRule.classList.toggle(
                "is-met",
                showRequirements && hasMinimumLength
            );
            lengthRule.classList.toggle(
                "is-missing",
                showRequirements && !hasMinimumLength
            );
        }
        hint.querySelector('[data-password-rule="number"]').classList.toggle(
            "is-met",
            showRequirements && hasNumber
        );
        hint.querySelector('[data-password-rule="number"]').classList.toggle(
            "is-missing",
            showRequirements && !hasNumber
        );
        hint.querySelector('[data-password-rule="special"]').classList.toggle(
            "is-met",
            showRequirements && hasSpecialCharacter
        );
        hint.querySelector('[data-password-rule="special"]').classList.toggle(
            "is-missing",
            showRequirements && !hasSpecialCharacter
        );

        return passwordIsValid;
    }

    input.addEventListener("input", update);
    update();

    return {
        validate: function() {
            submitted = true;
            return update();
        },
        reset: function() {
            submitted = false;
            input.value = "";
            update();
        }
    };
};
