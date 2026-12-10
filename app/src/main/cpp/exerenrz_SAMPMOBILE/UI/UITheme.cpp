/* @exrn:id-exeren-core */
#include "UITheme.h"

namespace UITheme {

void setReduceMotion(bool enabled)
{
	reduceMotion = enabled;
}

bool isReduceMotion()
{
	return reduceMotion;
}

} // namespace UITheme