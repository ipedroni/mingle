"""Translation helpers for KCC without a Qt application."""


class QCoreApplication:
    @staticmethod
    def translate(_context, message):
        return message


def tr_arg(message, *values):
    for index, value in enumerate(values, 1):
        message = message.replace(f"%{index}", str(value))
    return message
